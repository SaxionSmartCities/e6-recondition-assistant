import { useCallback, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  Alert,
  Badge,
  Breadcrumbs,
  Button,
  Container,
  Grid,
  Group,
  Modal,
  Select,
  Stack,
  Tabs,
  Text,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { toast } from 'react-toastify';
import type {
  ConfigurationRuleRead,
  ConfigurationVersionRead,
  CreateRuleRequest,
  OverrideMode,
  RuleType,
  UpdateRuleRequest,
} from '@api/model';
import { useAuth } from '../../context/useAuth';
import { deviceTypesService } from '../../services/device-types.service';
import { deviceFamiliesService } from '../../services/device-families.service';
import {
  configurationSets,
  configurationVersions,
  riskManagement,
  rulesCatalog,
  sectionDefinitions,
} from '../../services/configurations.service';
import { useRequest } from './useRequest';
import {
  errorKey,
  Message,
  ruleTypeForPhase,
  useCapabilities,
  useUnsavedChanges,
} from './configurationShared';
import { VersionSettingsCard } from './VersionSettingsCard';
import { DraftSectionEditor } from './DraftSectionEditor';
import { DraftRuleEditor } from './DraftRuleEditor';
import { PublicationReview } from './PublicationReview';

export function DraftEditor() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const { versionId } = useParams();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [publishModalOpen, setPublishModalOpen] = useState(false);
  const load = useCallback(async () => {
    const version = (await configurationVersions.getConfigurationVersion(Number(versionId))).data;
    const sets = (await configurationSets.listConfigurationSets()).data;
    return { version, set: sets.find((s) => s.id === version.configurationSetId) };
  }, [versionId]);
  const result = useRequest(load, !!user && !!versionId);
  const isFamilySet = result.data?.set?.deviceFamilyId != null;
  const loadDefinitions = useCallback(() => sectionDefinitions(Number(versionId)), [versionId]);
  const definitions = useRequest(
    loadDefinitions,
    !!user && !!versionId && result.data?.version.status === 'DRAFT',
  );
  const loadRules = useCallback(async () => (await rulesCatalog.listRules()).data, []);
  const catalog = useRequest(
    loadRules,
    !!user && !!versionId && result.data?.version.status === 'DRAFT',
  );
  const deviceTypeId = result.data?.set?.deviceTypeId;
  const loadDevice = useCallback(
    () => deviceTypesService.getDeviceType(deviceTypeId!),
    [deviceTypeId],
  );
  const device = useRequest(
    loadDevice,
    !isFamilySet && !!result.data?.set?.deviceTypeId && result.data?.version.status === 'DRAFT',
  );
  const deviceFamilyId = result.data?.set?.deviceFamilyId;
  const loadFamily = useCallback(
    () => deviceFamiliesService.getDeviceFamily(deviceFamilyId!),
    [deviceFamilyId],
  );
  const familyInfo = useRequest(
    loadFamily,
    isFamilySet && !!result.data?.set?.deviceFamilyId && result.data?.version.status === 'DRAFT',
  );
  const loadRiskCharacteristics = useCallback(
    async () => (await riskManagement.listRiskManagementCharacteristics()).data,
    [],
  );
  const riskCharacteristics = useRequest(
    loadRiskCharacteristics,
    !!user && result.data?.version.status === 'DRAFT',
  );
  const effectiveFamilyId = result.data?.set?.deviceFamilyId ?? device.data?.deviceFamilyId;
  const [editing, setEditing] = useState<number | null>(null);
  const [order, setOrder] = useState('0');
  const [required, setRequired] = useState(false);
  const [mode, setMode] = useState<OverrideMode>('REPLACE');
  const [ruleIds, setRuleIds] = useState<number[]>([]);
  const [dirty, setDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [definition, setDefinition] = useState<string | null>(null);
  const [lowerCutoff, setLowerCutoff] = useState('');
  const [upperCutoff, setUpperCutoff] = useState('');
  const [resetCutoffs, setResetCutoffs] = useState(false);
  const [scrapOnAllScoredRulesFail, setScrapOnAllScoredRulesFail] = useState(false);
  const [ruleWeights, setRuleWeights] = useState<Record<number, string>>({});
  const [rule, setRule] = useState<ConfigurationRuleRead | 'new' | null>(null);
  const [ruleKey, setRuleKey] = useState('');
  const [ruleName, setRuleName] = useState('');
  const [prompt, setPrompt] = useState('');
  const [family, setFamily] = useState('');
  const [ruleType, setRuleType] = useState<RuleType>('SAFETY_GATE');
  const [scrapOnFailure, setScrapOnFailure] = useState(false);
  const [handlingInstructions, setHandlingInstructions] = useState('');
  const [hazardousAnswer, setHazardousAnswer] = useState<string | null>(null);
  const [safetyPriority, setSafetyPriority] = useState<string | null>(null);
  const [riskCharacteristicId, setRiskCharacteristicId] = useState<string | null>(null);
  const [photoRequired, setPhotoRequired] = useState(false);
  const [fixable, setFixable] = useState(false);
  const [correctiveAction, setCorrectiveAction] = useState('');
  const [createdRuleId, setCreatedRuleId] = useState<number | null>(null);
  const [conflicted, setConflicted] = useState(false);
  const [reviewing, setReviewing] = useState(false);
  useUnsavedChanges(dirty || !!createdRuleId);
  const writable =
    result.data?.version.status === 'DRAFT' && capabilities.canWriteSet(result.data.set);

  function choose(section: ConfigurationVersionRead['sections'][number]) {
    if ((dirty || createdRuleId) && !window.confirm(t('configuration.discard'))) return;
    setEditing(section.id);
    setOrder(String(section.sortOrder));
    setRequired(section.required);
    setMode(section.overrideMode);
    setRuleIds(section.rules.map((r) => r.rule.id));
    setLowerCutoff(section.scoreLowerCutoff != null ? String(section.scoreLowerCutoff) : '');
    setUpperCutoff(section.scoreUpperCutoff != null ? String(section.scoreUpperCutoff) : '');
    setResetCutoffs(false);
    setScrapOnAllScoredRulesFail(!!section.scrapOnAllScoredRulesFail);
    const weights: Record<number, string> = {};
    section.rules.forEach((r) => {
      if (r.scoreWeight != null) {
        weights[r.rule.id] = String(r.scoreWeight);
      }
    });
    setRuleWeights(weights);
    setRule(null);
    setCreatedRuleId(null);
    setDirty(false);
    setConflicted(false);
    setReviewing(false);
  }

  async function createSection() {
    if (!definition || dirty) return;
    setSaving(true);
    try {
      await configurationVersions.createSection(Number(versionId), {
        sectionDefinitionKey: definition,
        overrideMode: 'REPLACE',
        required: false,
        sortOrder: result.data?.version.sections.length ?? 0,
        ruleIds: [],
      });
      setDefinition(null);
      await result.reload();
    } catch (e) {
      result.setError(e);
    } finally {
      setSaving(false);
    }
  }

  function chooseRule(selected: ConfigurationRuleRead | 'new') {
    if ((dirty || createdRuleId) && !window.confirm(t('configuration.discard'))) return;
    setRule(selected);
    setCreatedRuleId(null);
    setRuleKey(selected === 'new' ? '' : selected.ruleKey);
    setRuleName(selected === 'new' ? '' : selected.displayName);
    setPrompt(selected === 'new' ? '' : (selected.prompt ?? ''));
    setFamily(
      selected === 'new'
        ? result.data?.set?.deviceFamilyId != null
          ? String(result.data.set.deviceFamilyId)
          : ''
        : String(selected.deviceFamilyId ?? ''),
    );
    setScrapOnFailure(selected === 'new' ? false : !!selected.scrapOnFailure);
    setHandlingInstructions(selected === 'new' ? '' : (selected.handlingInstructions ?? ''));
    setHazardousAnswer(selected === 'new' ? null : (selected.hazardousAnswer ?? null));
    setSafetyPriority(selected === 'new' ? null : (selected.safetyPriority ?? null));
    setRiskCharacteristicId(
      selected === 'new' || selected.riskCharacteristicId == null
        ? null
        : String(selected.riskCharacteristicId),
    );
    setPhotoRequired(selected === 'new' ? false : !!selected.photoRequired);
    setFixable(selected === 'new' ? false : !!selected.fixable);
    setCorrectiveAction(selected === 'new' ? '' : (selected.correctiveAction ?? ''));
    const section = result.data?.version.sections.find((s) => s.id === editing);
    setRuleType(
      selected === 'new'
        ? (ruleTypeForPhase(
            definitions.data?.find((d) => d.key === section?.sectionDefinitionKey)?.phaseType,
          ) ?? 'SAFETY_GATE')
        : selected.ruleType,
    );
    setDirty(false);
  }

  async function saveRule() {
    const section = result.data?.version.sections.find((s) => s.id === editing);
    if (
      !writable ||
      !section ||
      !rule ||
      (rule !== 'new' && !capabilities.canWriteRule(rule.organizationId)) ||
      !ruleName.trim() ||
      (rule === 'new' && !ruleKey.trim()) ||
      (ruleType === 'SAFETY_GATE' && !hazardousAnswer)
    )
      return;
    if (family && (!Number.isInteger(Number(family)) || Number(family) <= 0)) {
      result.setError({ response: { status: 400 }, isAxiosError: true });
      return;
    }
    const targetFamilyId = family
      ? Number(family)
      : (result.data?.set?.deviceFamilyId ?? undefined);

    let fields: Record<string, unknown> = {
      ruleType,
      displayName: ruleName.trim(),
      prompt,
      deviceFamilyId: targetFamilyId,
      ...(handlingInstructions.trim() ? { handlingInstructions: handlingInstructions.trim() } : {}),
    };

    if (ruleType === 'SAFETY_GATE') {
      fields = {
        ...fields,
        hazardousAnswer: hazardousAnswer as 'YES' | 'NO',
        ...(safetyPriority ? { safetyPriority: safetyPriority as 'NORMAL' | 'URGENT' } : {}),
        ...(scrapOnFailure ? { scrapOnFailure: true } : {}),
        ...(riskCharacteristicId ? { riskCharacteristicId: Number(riskCharacteristicId) } : {}),
      };
      if (rule !== 'new' && !riskCharacteristicId && rule.riskCharacteristicId != null) {
        fields.resetRiskCharacteristic = true;
      }
    } else if (ruleType === 'INSPECTION_POINT') {
      fields = {
        ...fields,
        ...(photoRequired ? { photoRequired: true } : {}),
        ...(fixable ? { fixable: true } : {}),
        ...(fixable && correctiveAction.trim()
          ? { correctiveAction: correctiveAction.trim() }
          : {}),
      };
    } else if (ruleType === 'APPROVED_ACTION') {
      // only base fields
    }

    setSaving(true);
    try {
      if (rule === 'new') {
        const id =
          createdRuleId ??
          (
            await configurationVersions.createRule(Number(versionId), {
              ...fields,
              ruleKey: ruleKey.trim(),
            } as CreateRuleRequest)
          ).data.id;
        setCreatedRuleId(id);
        if (!section.rules.some((r) => r.rule.id === id))
          await configurationVersions.updateSection(Number(versionId), section.id, {
            sectionDefinitionKey: section.sectionDefinitionKey,
            overrideMode: section.overrideMode,
            required: section.required,
            sortOrder: section.sortOrder,
            ruleIds: [...section.rules.map((r) => r.rule.id), id],
            recordVersion: section.recordVersion,
          });
      } else {
        const latestRule = section.rules.find((entry) => entry.rule.id === rule.id)?.rule;
        if (!latestRule) throw new Error('Rule no longer linked');
        await configurationVersions.updateRule(Number(versionId), rule.id, {
          ...fields,
          recordVersion: latestRule.recordVersion,
        } as UpdateRuleRequest);
      }
      setRule(null);
      setCreatedRuleId(null);
      setEditing(null);
      setDirty(false);
      await result.reload();
    } catch (e) {
      result.setError(e);
      setDirty(true);
      if (errorKey(e) === 'conflict') {
        setConflicted(true);
        setReviewing(false);
      }
    } finally {
      setSaving(false);
    }
  }

  async function save() {
    const section = result.data?.version.sections.find((s) => s.id === editing);
    if (!writable || !section || !Number.isInteger(Number(order)) || !order.trim()) return;
    const hasLower = lowerCutoff.trim() !== '';
    const hasUpper = upperCutoff.trim() !== '';
    if (
      hasLower !== hasUpper ||
      (hasLower &&
        (isNaN(Number(lowerCutoff)) ||
          isNaN(Number(upperCutoff)) ||
          Number(lowerCutoff) < 0 ||
          Number(upperCutoff) > 10 ||
          Number(lowerCutoff) > Number(upperCutoff)))
    ) {
      result.setError({ response: { status: 400 }, isAxiosError: true });
      return;
    }
    const hasCustomWeights = Object.values(ruleWeights).some((w) => w != null && w.trim() !== '');
    setSaving(true);
    try {
      await configurationVersions.updateSection(Number(versionId), section.id, {
        sectionDefinitionKey: section.sectionDefinitionKey,
        overrideMode: mode,
        required,
        sortOrder: Number(order),
        recordVersion: section.recordVersion,
        ...(resetCutoffs ? { resetScoreCutoffs: true } : {}),
        ...(hasLower && hasUpper
          ? { scoreLowerCutoff: Number(lowerCutoff), scoreUpperCutoff: Number(upperCutoff) }
          : {}),
        scrapOnAllScoredRulesFail,
        ...(hasCustomWeights
          ? {
              ruleLinks: ruleIds.map((id) => ({
                ruleId: id,
                scoreWeight:
                  ruleWeights[id] != null && ruleWeights[id].trim() !== ''
                    ? Number(ruleWeights[id])
                    : null,
              })),
            }
          : { ruleIds }),
      });
      setDirty(false);
      setEditing(null);
      await result.reload();
    } catch (e) {
      result.setError(e);
      if (errorKey(e) === 'conflict') {
        setConflicted(true);
        setReviewing(false);
      }
    } finally {
      setSaving(false);
    }
  }

  function move(index: number, delta: number) {
    const target = index + delta;
    if (target < 0 || target >= ruleIds.length) return;
    const next = [...ruleIds];
    [next[index], next[target]] = [next[target], next[index]];
    setRuleIds(next);
    setDirty(true);
  }

  const currentEditingSection = result.data?.version.sections.find((s) => s.id === editing);

  return (
    <Container size="md" ml={0} py="xl">
      <Stack>
        <Breadcrumbs>
          <Link to={`/configurations${params.toString() ? `?${params}` : ''}`}>
            {t('configuration.title')}
          </Link>
          {result.data?.set && (
            <Link
              to={`/configurations/sets/${result.data.set.id}${params.toString() ? `?${params}` : ''}`}
            >
              {result.data.set.displayName}
            </Link>
          )}
          {result.data && (
            <Text>
              {t('configuration.version')} {result.data.version.versionNumber}
            </Text>
          )}
        </Breadcrumbs>
        {result.data && (
          <Link
            to={`/configurations/sets/${result.data.version.configurationSetId}${params.toString() ? `?${params}` : ''}`}
          >
            {t('configuration.backVersions')}
          </Link>
        )}
        <Group justify="space-between" align="flex-start" wrap="wrap" gap="md">
          <Stack gap="xs">
            <Group align="center" gap="sm">
              <Title>
                {t('configuration.version')} {result.data?.version.versionNumber}
              </Title>
              {result.data?.set &&
                (isFamilySet ? (
                  <Badge color="indigo">{t('configuration.familySet')}</Badge>
                ) : (
                  <Badge color="teal">{t('configuration.typeSet')}</Badge>
                ))}
              {result.data?.set && (
                <Badge variant="outline">
                  {result.data.set.scopeType === 'GLOBAL'
                    ? t('configuration.globalScope', 'Global')
                    : `${t('configuration.organizationScope', 'Organization')} (${result.data.set.organizationId ?? ''})`}
                </Badge>
              )}
            </Group>
            {result.data?.set && (
              <Text size="sm" c="dimmed">
                {t('configuration.target', 'Target')}:{' '}
                <Text span fw={500} c="var(--mantine-color-text)">
                  {isFamilySet
                    ? (familyInfo.data?.displayName ?? `#${result.data.set.deviceFamilyId}`)
                    : (device.data?.displayName ?? `#${result.data.set.deviceTypeId}`)}
                </Text>
                {' · '}
                {t('configuration.name', 'Set')}:{' '}
                <Text span fw={500} c="var(--mantine-color-text)">
                  {result.data.set.displayName}
                </Text>
              </Text>
            )}
          </Stack>

          {result.data && (
            <Group gap="xs">
              <Button
                variant="default"
                size="sm"
                component={Link}
                to={`/configurations/preview?${isFamilySet ? `deviceFamily=${result.data.set?.deviceFamilyId}` : `deviceType=${result.data.set?.deviceTypeId}`}`}
              >
                {t('configuration.previewWorkflow', 'Preview workflow')}
              </Button>
              {writable && (
                <Button
                  color="green"
                  size="sm"
                  onClick={() => setPublishModalOpen(true)}
                >
                  {t('configuration.reviewAndPublish', 'Review Impact & Publish')}
                </Button>
              )}
            </Group>
          )}
        </Group>
        {result.loading && <Text>{t('busy')}</Text>}
        <Message
          error={result.error}
          retry={() => {
            if (!dirty || window.confirm(t('configuration.reconcile')))
              void result.reload().then((ok) => {
                if (ok && conflicted) setReviewing(true);
              });
          }}
        />
        {conflicted && reviewing && (
          <Alert color="yellow">
            <Text>{t('configuration.reviewLatest')}</Text>
            <pre style={{ whiteSpace: 'pre-wrap' }}>
              {JSON.stringify(
                result.data?.version.sections.find((s) => s.id === editing) ?? null,
                null,
                2,
              )}
            </pre>
            <Button onClick={() => setConflicted(false)}>
              {t('configuration.confirmOverwrite')}
            </Button>
          </Alert>
        )}
        {result.data && (
          <>
            <Text fw={700}>
              {result.data.version.status} —{' '}
              {writable ? t('configuration.editable') : t('configuration.readOnly')}
            </Text>
            <Tabs defaultValue="content">
              <Tabs.List mb="md">
                <Tabs.Tab value="content">
                  {t('configuration.contentAndRules', 'Content & Rules')}
                </Tabs.Tab>
                <Tabs.Tab value="settings">
                  {t('configuration.versionSettings', 'Version settings')}
                </Tabs.Tab>
              </Tabs.List>

              <Tabs.Panel value="content" keepMounted>
                <Stack gap="md">
                  {writable && (
                    <Group align="end">
                      <Select
                        label={t('configuration.definition')}
                        value={definition}
                        onChange={setDefinition}
                        data={(definitions.data ?? [])
                          .filter(
                            (d) =>
                              (d.organizationId == null ||
                                (result.data!.set?.scopeType === 'ORGANIZATION' &&
                                  d.organizationId === result.data!.set.organizationId)) &&
                              !result.data!.version.sections.some(
                                (s) => s.sectionDefinitionKey === d.key,
                              ),
                          )
                          .map((d) => ({ value: d.key, label: d.displayName }))}
                      />
                      <Button
                        disabled={!definition || dirty}
                        loading={saving}
                        onClick={() => void createSection()}
                      >
                        {t('configuration.addSection')}
                      </Button>
                      <Message error={definitions.error} retry={() => void definitions.reload()} />
                    </Group>
                  )}
                  {result.data.version.sections.length === 0 && (
                    <Text>{t('configuration.emptySections')}</Text>
                  )}
                  <Grid>
                    <Grid.Col span={{ base: 12, md: 4 }}>
                      <Stack>
                        <Title order={2}>{t('configuration.sections')}</Title>
                        {[...result.data.version.sections]
                          .sort((a, b) => a.sortOrder - b.sortOrder)
                          .map((section) => (
                            <Button
                              key={section.id}
                              variant={editing === section.id ? 'filled' : 'light'}
                              aria-pressed={editing === section.id}
                              disabled={!writable || saving}
                              onClick={() => choose(section)}
                            >
                              {section.sortOrder}. {section.sectionDefinitionKey}
                            </Button>
                          ))}
                      </Stack>
                    </Grid.Col>
                    <Grid.Col span={{ base: 12, md: 8 }}>
                      {editing == null && <Text>{t('configuration.selectSection')}</Text>}
                      {writable &&
                        result.data.version.sections
                          .filter((section) => editing === section.id)
                          .map((section) => (
                            <Stack key={section.id} gap="xs">
                              <Group>
                                <Text fw={600}>
                                  {section.sortOrder}. {section.sectionDefinitionKey}
                                </Text>
                              </Group>
                              {section.rules.map(({ rule: item, scoreWeight }) => (
                                <Group key={item.id}>
                                  <Text>
                                    • {item.displayName} ({item.ruleKey}, {item.ruleType}
                                    {scoreWeight != null
                                      ? `, ${t('configuration.ruleWeight', { weight: scoreWeight })}`
                                      : ''}
                                    )
                                  </Text>
                                  {writable && capabilities.canWriteRule(item.organizationId) && (
                                    <Button size="xs" onClick={() => chooseRule(item)}>
                                      {t('configuration.editRule')}
                                    </Button>
                                  )}
                                </Group>
                              ))}
                              {editing === section.id && !rule && currentEditingSection && (
                                <DraftSectionEditor
                                  section={currentEditingSection}
                                  isFamilySet={isFamilySet}
                                  order={order}
                                  setOrder={setOrder}
                                  required={required}
                                  setRequired={setRequired}
                                  mode={mode}
                                  setMode={setMode}
                                  lowerCutoff={lowerCutoff}
                                  setLowerCutoff={setLowerCutoff}
                                  upperCutoff={upperCutoff}
                                  setUpperCutoff={setUpperCutoff}
                                  resetCutoffs={resetCutoffs}
                                  setResetCutoffs={setResetCutoffs}
                                  scrapOnAllScoredRulesFail={scrapOnAllScoredRulesFail}
                                  setScrapOnAllScoredRulesFail={setScrapOnAllScoredRulesFail}
                                  ruleIds={ruleIds}
                                  ruleWeights={ruleWeights}
                                  setRuleWeights={setRuleWeights}
                                  moveRule={move}
                                  removeRule={(id) => {
                                    setRuleIds(ruleIds.filter((item) => item !== id));
                                    setDirty(true);
                                  }}
                                  linkRule={(id) => {
                                    setRuleIds([...ruleIds, id]);
                                    setDirty(true);
                                  }}
                                  catalogRules={catalog.data ?? []}
                                  catalogError={catalog.error}
                                  reloadCatalog={() => void catalog.reload()}
                                  deviceOrFamilyError={isFamilySet ? familyInfo.error : device.error}
                                  reloadDeviceOrFamily={() =>
                                    void (isFamilySet ? familyInfo.reload() : device.reload())
                                  }
                                  effectiveFamilyId={effectiveFamilyId}
                                  scopeType={result.data?.set?.scopeType}
                                  organizationId={result.data?.set?.organizationId}
                                  sectionPhaseType={
                                    definitions.data?.find((d) => d.key === section.sectionDefinitionKey)
                                      ?.phaseType
                                  }
                                  conflicted={conflicted}
                                  dirty={dirty}
                                  saving={saving}
                                  setDirty={setDirty}
                                  onSave={() => void save()}
                                />
                              )}
                              {editing === section.id && (
                                <>
                                  <Button size="xs" onClick={() => chooseRule('new')}>
                                    {t('configuration.addRule')}
                                  </Button>
                                  {rule && (
                                    <DraftRuleEditor
                                      rule={rule}
                                      createdRuleId={createdRuleId}
                                      conflicted={conflicted}
                                      saving={saving}
                                      ruleKey={ruleKey}
                                      setRuleKey={setRuleKey}
                                      ruleName={ruleName}
                                      setRuleName={setRuleName}
                                      ruleType={ruleType}
                                      setRuleType={setRuleType}
                                      prompt={prompt}
                                      setPrompt={setPrompt}
                                      family={family}
                                      setFamily={setFamily}
                                      handlingInstructions={handlingInstructions}
                                      setHandlingInstructions={setHandlingInstructions}
                                      hazardousAnswer={hazardousAnswer}
                                      setHazardousAnswer={setHazardousAnswer}
                                      safetyPriority={safetyPriority}
                                      setSafetyPriority={setSafetyPriority}
                                      riskCharacteristicId={riskCharacteristicId}
                                      setRiskCharacteristicId={setRiskCharacteristicId}
                                      riskCharacteristics={riskCharacteristics.data ?? []}
                                      scrapOnFailure={scrapOnFailure}
                                      setScrapOnFailure={setScrapOnFailure}
                                      photoRequired={photoRequired}
                                      setPhotoRequired={setPhotoRequired}
                                      fixable={fixable}
                                      setFixable={setFixable}
                                      correctiveAction={correctiveAction}
                                      setCorrectiveAction={setCorrectiveAction}
                                      setDirty={setDirty}
                                      onSave={() => void saveRule()}
                                    />
                                  )}
                                </>
                              )}
                              <Button
                                variant="default"
                                disabled={saving}
                                onClick={() => {
                                  if (
                                    (dirty || createdRuleId) &&
                                    !window.confirm(t('configuration.discard'))
                                  )
                                    return;
                                  setEditing(null);
                                  setRule(null);
                                  setDirty(false);
                                  setCreatedRuleId(null);
                                  setConflicted(false);
                                }}
                              >
                                {t('cancel')}
                              </Button>
                            </Stack>
                          ))}
                    </Grid.Col>
                  </Grid>
                </Stack>
              </Tabs.Panel>

              <Tabs.Panel value="settings" keepMounted>
                <Stack gap="md">
                  {result.data.set && (
                    <VersionSettingsCard
                      version={result.data.version}
                      set={result.data.set}
                      writable={writable}
                      onUpdated={() => void result.reload()}
                    />
                  )}
                  {result.data.version.metadata?.statusInstructions &&
                    typeof result.data.version.metadata.statusInstructions === 'object' &&
                    Object.keys(result.data.version.metadata.statusInstructions).length > 0 && (
                      <Stack gap="xs">
                        <Title order={3}>{t('configuration.statusInstructions')}</Title>
                        {Object.entries(
                          result.data.version.metadata.statusInstructions as Record<string, string>,
                        ).map(([st, text]) => (
                          <Text key={st}>
                            <Text span fw={600}>
                              {st}:
                            </Text>{' '}
                            {text}
                          </Text>
                        ))}
                      </Stack>
                    )}
                </Stack>
              </Tabs.Panel>
            </Tabs>
          </>
        )}
        {writable && result.data && (
          <Modal
            opened={publishModalOpen}
            onClose={() => setPublishModalOpen(false)}
            title={t('publication.title', 'Publication impact')}
            size="lg"
          >
            <PublicationReview
              key={`publish-modal-${result.data.version.id}`}
              setId={result.data.version.configurationSetId}
              versionId={result.data.version.id}
              onPublished={() => {
                setPublishModalOpen(false);
                toast.success(t('configuration.versionPublished', 'Version published successfully.'));
                navigate(`/configurations/versions/${result.data?.version.id}${params.toString() ? `?${params}` : ''}`);
              }}
            />
          </Modal>
        )}
      </Stack>
    </Container>
  );
}
