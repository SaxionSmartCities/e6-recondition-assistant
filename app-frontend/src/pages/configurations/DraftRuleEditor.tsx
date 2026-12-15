import { Alert, Button, Checkbox, Select, Stack, TextInput } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { ConfigurationRuleRead, RuleType } from '@api/model';

export interface DraftRuleEditorProps {
  rule: ConfigurationRuleRead | 'new';
  createdRuleId: number | null;
  conflicted: boolean;
  saving: boolean;
  ruleKey: string;
  setRuleKey: (v: string) => void;
  ruleName: string;
  setRuleName: (v: string) => void;
  ruleType: RuleType;
  setRuleType: (v: RuleType) => void;
  prompt: string;
  setPrompt: (v: string) => void;
  family: string;
  setFamily: (v: string) => void;
  handlingInstructions: string;
  setHandlingInstructions: (v: string) => void;
  hazardousAnswer: string | null;
  setHazardousAnswer: (v: string | null) => void;
  safetyPriority: string | null;
  setSafetyPriority: (v: string | null) => void;
  riskCharacteristicId: string | null;
  setRiskCharacteristicId: (v: string | null) => void;
  riskCharacteristics: Array<{ id: number; characteristic: string; code: string }>;
  scrapOnFailure: boolean;
  setScrapOnFailure: (v: boolean) => void;
  photoRequired: boolean;
  setPhotoRequired: (v: boolean) => void;
  fixable: boolean;
  setFixable: (v: boolean) => void;
  correctiveAction: string;
  setCorrectiveAction: (v: string) => void;
  setDirty: (v: boolean) => void;
  onSave: () => void;
}

export function DraftRuleEditor({
  rule,
  createdRuleId,
  conflicted,
  saving,
  ruleKey,
  setRuleKey,
  ruleName,
  setRuleName,
  ruleType,
  setRuleType,
  prompt,
  setPrompt,
  family,
  setFamily,
  handlingInstructions,
  setHandlingInstructions,
  hazardousAnswer,
  setHazardousAnswer,
  safetyPriority,
  setSafetyPriority,
  riskCharacteristicId,
  setRiskCharacteristicId,
  riskCharacteristics,
  scrapOnFailure,
  setScrapOnFailure,
  photoRequired,
  setPhotoRequired,
  fixable,
  setFixable,
  correctiveAction,
  setCorrectiveAction,
  setDirty,
  onSave,
}: DraftRuleEditorProps) {
  const { t } = useTranslation();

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
          setDirty(true);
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
          setDirty(true);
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
            setDirty(true);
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
        label={t('configuration.description')}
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
          setDirty(true);
        }}
      />
      <TextInput
        label={t('configuration.family')}
        disabled={!!createdRuleId}
        value={family}
        onChange={(e) => {
          setFamily(e.currentTarget.value);
          setDirty(true);
        }}
      />
      <TextInput
        label={t('configuration.handlingInstructions')}
        disabled={!!createdRuleId}
        value={handlingInstructions}
        onChange={(e) => {
          setHandlingInstructions(e.currentTarget.value);
          setDirty(true);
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
              setDirty(true);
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
              setDirty(true);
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
              setDirty(true);
            }}
          />
          <Checkbox
            label={t('configuration.scrapOnFailure')}
            disabled={!!createdRuleId}
            checked={scrapOnFailure}
            onChange={(e) => {
              setScrapOnFailure(e.currentTarget.checked);
              setDirty(true);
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
              setDirty(true);
            }}
          />
          <Checkbox
            label={t('configuration.fixable')}
            disabled={!!createdRuleId}
            checked={fixable}
            onChange={(e) => {
              setFixable(e.currentTarget.checked);
              setDirty(true);
            }}
          />
          {fixable && (
            <TextInput
              label={t('configuration.correctiveAction')}
              disabled={!!createdRuleId}
              value={correctiveAction}
              onChange={(e) => {
                setCorrectiveAction(e.currentTarget.value);
                setDirty(true);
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
        onClick={onSave}
      >
        {createdRuleId ? t('configuration.retryLink') : t('configuration.saveRule')}
      </Button>
    </Stack>
  );
}
