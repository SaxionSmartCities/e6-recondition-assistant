import { useCallback, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  ActionIcon,
  Alert,
  Badge,
  Breadcrumbs,
  Button,
  Card,
  Container,
  Grid,
  Group,
  Modal,
  Paper,
  Select,
  Stack,
  Tabs,
  Text,
  Title,
} from '@mantine/core';
import { ChevronDownIcon, ChevronUpIcon, LinkIcon, PlusIcon, TrashIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import { toast } from 'react-toastify';
import type {
  ConfigurationRuleRead,
  ConfigurationSectionRead,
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
import { LinkCatalogRuleModal } from './LinkCatalogRuleModal';

export function DraftEditor() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const { versionId } = useParams();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [publishModalOpen, setPublishModalOpen] = useState(false);
  const [deleteModalOpen, setDeleteModalOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [sectionToDelete, setSectionToDelete] = useState<ConfigurationSectionRead | null>(null);
  const [deletingSection, setDeletingSection] = useState(false);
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
  const [linkModalOpen, setLinkModalOpen] = useState(false);
  const [modalSection, setModalSection] = useState<
    ConfigurationVersionRead['sections'][number] | null
  >(null);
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

  function chooseRule(
    selected: ConfigurationRuleRead | 'new',
    sectionOverride?: ConfigurationVersionRead['sections'][number],
  ) {
    if ((dirty || createdRuleId) && !window.confirm(t('configuration.discard'))) return;
    const targetSection =
      sectionOverride ?? result.data?.version.sections.find((s) => s.id === editing);
    if (targetSection && editing !== targetSection.id) {
      setEditing(targetSection.id);
      setOrder(String(targetSection.sortOrder));
      setRequired(targetSection.required);
      setMode(targetSection.overrideMode);
      setRuleIds(targetSection.rules.map((r) => r.rule.id));
      setLowerCutoff(
        targetSection.scoreLowerCutoff != null ? String(targetSection.scoreLowerCutoff) : '',
      );
      setUpperCutoff(
        targetSection.scoreUpperCutoff != null ? String(targetSection.scoreUpperCutoff) : '',
      );
      setResetCutoffs(false);
      setScrapOnAllScoredRulesFail(!!targetSection.scrapOnAllScoredRulesFail);
      const weights: Record<number, string> = {};
      targetSection.rules.forEach((r) => {
        if (r.scoreWeight != null) {
          weights[r.rule.id] = String(r.scoreWeight);
        }
      });
      setRuleWeights(weights);
    }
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
    const section = targetSection ?? result.data?.version.sections.find((s) => s.id === editing);
    setRuleType(
      selected === 'new'
        ? (ruleTypeForPhase(
            definitions.data?.find((d) => d.key === section?.sectionDefinitionKey)?.phaseType,
          ) ?? 'SAFETY_GATE')
        : selected.ruleType,
    );
    setDirty(false);
  }

  function handleLinkRuleFromModal(ruleId: number) {
    if (!ruleIds.includes(ruleId)) {
      setRuleIds([...ruleIds, ruleId]);
      setDirty(true);
      toast.success(t('configuration.ruleLinked', 'Rule linked successfully.'));
    }
  }

  async function handleDeleteDraft() {
    if (!result.data?.version) return;
    setDeleting(true);
    try {
      const setId = result.data.version.configurationSetId;
      const setVersions = await configurationSets.listConfigurationVersions(setId);
      await configurationVersions.deleteConfigurationVersion(Number(versionId));
      toast.success(t('configuration.draftDeleted', 'Draft configuration deleted successfully.'));
      if (setVersions.data.length <= 1) {
        navigate(`/configurations${params.toString() ? `?${params}` : ''}`);
      } else {
        navigate(
          `/configurations/sets/${setId}${params.toString() ? `?${params}` : ''}`,
        );
      }
    } catch (e) {
      result.setError(e);
      setDeleteModalOpen(false);
    } finally {
      setDeleting(false);
    }
  }

  async function handleDeleteSection() {
    if (!sectionToDelete) return;
    setDeletingSection(true);
    try {
      await configurationVersions.deleteSection(Number(versionId), sectionToDelete.id);
      toast.success(t('configuration.sectionDeleted', 'Section removed successfully.'));
      if (editing === sectionToDelete.id) {
        setEditing(null);
        setRule(null);
        setDirty(false);
      }
      setSectionToDelete(null);
      await result.reload();
    } catch (e) {
      result.setError(e);
      setSectionToDelete(null);
    } finally {
      setDeletingSection(false);
    }
  }

  async function moveSection(sectionId: number, delta: -1 | 1) {
    if (!result.data || !writable || saving) return;
    const sorted = [...result.data.version.sections].sort((a, b) => a.sortOrder - b.sortOrder);
    const index = sorted.findIndex((s) => s.id === sectionId);
    if (index < 0) return;
    const targetIndex = index + delta;
    if (targetIndex < 0 || targetIndex >= sorted.length) return;

    const currentSec = sorted[index];
    const targetSec = sorted[targetIndex];

    setSaving(true);
    try {
      await configurationVersions.updateSection(Number(versionId), currentSec.id, {
        sectionDefinitionKey: currentSec.sectionDefinitionKey,
        overrideMode: currentSec.overrideMode,
        required: currentSec.required,
        sortOrder: targetSec.sortOrder,
        ruleIds: currentSec.rules.map((r) => r.rule.id),
        recordVersion: currentSec.recordVersion,
      });
      await configurationVersions.updateSection(Number(versionId), targetSec.id, {
        sectionDefinitionKey: targetSec.sectionDefinitionKey,
        overrideMode: targetSec.overrideMode,
        required: targetSec.required,
        sortOrder: currentSec.sortOrder,
        ruleIds: targetSec.rules.map((r) => r.rule.id),
        recordVersion: targetSec.recordVersion,
      });
      await result.reload();
    } catch (e) {
      result.setError(e);
    } finally {
      setSaving(false);
    }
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
    <Container size="xl" ml={0} py="xl">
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
                <>
                  <Button
                    color="red"
                    variant="subtle"
                    size="sm"
                    onClick={() => setDeleteModalOpen(true)}
                  >
                    {t('configuration.deleteDraft', 'Delete draft')}
                  </Button>
                  <Button color="green" size="sm" onClick={() => setPublishModalOpen(true)}>
                    {t('configuration.reviewAndPublish', 'Review Impact & Publish')}
                  </Button>
                </>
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
                    <Grid.Col span={{ base: 12, md: 5 }}>
                      <Stack gap="md">
                        <Group justify="space-between" align="center">
                          <Title order={2}>
                            {t('configuration.sectionsAndRules', 'Sections & Rules')}
                          </Title>
                          <Badge variant="light">
                            {result.data.version.sections.length}{' '}
                            {t('configuration.sections', 'Sections')}
                          </Badge>
                        </Group>
                        {[...result.data.version.sections]
                          .sort((a, b) => a.sortOrder - b.sortOrder)
                          .map((section, sIndex, sArray) => {
                            const isSelectedSection = editing === section.id;
                            return (
                              <Card
                                key={section.id}
                                withBorder
                                p="sm"
                                radius="md"
                                style={{
                                  borderColor: isSelectedSection
                                    ? 'var(--mantine-color-blue-filled)'
                                    : undefined,
                                }}
                              >
                                <Stack gap="xs">
                                  <Group justify="space-between" align="center" wrap="nowrap">
                                    <Group gap="xs" align="center" style={{ flex: 1 }}>
                                      <Button
                                        variant={isSelectedSection && !rule ? 'filled' : 'light'}
                                        aria-pressed={isSelectedSection}
                                        disabled={!writable || saving}
                                        onClick={() => choose(section)}
                                        size="xs"
                                      >
                                        {section.sortOrder}. {section.sectionDefinitionKey}
                                      </Button>
                                      {section.required && (
                                        <Badge size="xs" color="blue">
                                          {t('configuration.required')}
                                        </Badge>
                                      )}
                                      {section.scoreLowerCutoff != null && (
                                        <Badge size="xs" color="violet">
                                          {section.scoreLowerCutoff} - {section.scoreUpperCutoff}
                                        </Badge>
                                      )}
                                      {!isFamilySet && section.overrideMode && (
                                        <Badge size="xs" variant="outline">
                                          {section.overrideMode}
                                        </Badge>
                                      )}
                                    </Group>

                                    {writable && (
                                      <Group gap={4}>
                                        <ActionIcon
                                          size="xs"
                                          variant="subtle"
                                          disabled={saving || sIndex === 0}
                                          onClick={() => void moveSection(section.id, -1)}
                                          aria-label={t('configuration.up')}
                                        >
                                          <ChevronUpIcon className="h-3.5 w-3.5" />
                                        </ActionIcon>
                                        <ActionIcon
                                          size="xs"
                                          variant="subtle"
                                          disabled={saving || sIndex === sArray.length - 1}
                                          onClick={() => void moveSection(section.id, 1)}
                                          aria-label={t('configuration.down')}
                                        >
                                          <ChevronDownIcon className="h-3.5 w-3.5" />
                                        </ActionIcon>
                                        <ActionIcon
                                          size="xs"
                                          variant="subtle"
                                          color="red"
                                          disabled={saving || deletingSection}
                                          onClick={(e) => {
                                            e.stopPropagation();
                                            setSectionToDelete(section);
                                          }}
                                          aria-label={t('configuration.removeSection', 'Remove section')}
                                        >
                                          <TrashIcon className="h-3.5 w-3.5" />
                                        </ActionIcon>
                                      </Group>
                                    )}
                                  </Group>

                                  <Stack gap="xs" ml="xs" mt="xs">
                                    {section.rules.length === 0 ? (
                                      <Text size="xs" c="dimmed">
                                        {t('configuration.emptyRules', 'No rules in this section.')}
                                      </Text>
                                    ) : (
                                      section.rules.map(({ rule: item, scoreWeight }) => {
                                        const isRuleSelected =
                                          isSelectedSection &&
                                          rule &&
                                          rule !== 'new' &&
                                          rule.id === item.id;
                                        return (
                                          <Paper
                                            key={item.id}
                                            withBorder
                                            p="xs"
                                            radius="sm"
                                            bg={
                                              isRuleSelected
                                                ? 'var(--mantine-color-blue-light)'
                                                : 'var(--mantine-color-gray-0)'
                                            }
                                            style={{
                                              borderColor: isRuleSelected
                                                ? 'var(--mantine-color-blue-filled)'
                                                : undefined,
                                            }}
                                          >
                                            <Group
                                              justify="space-between"
                                              align="center"
                                              wrap="nowrap"
                                            >
                                              <Stack gap={2} style={{ flex: 1, minWidth: 0 }}>
                                                <Group gap="xs" align="center">
                                                  <Text size="xs" fw={600} truncate>
                                                    • {item.displayName}
                                                  </Text>
                                                  <Badge
                                                    size="xs"
                                                    color={
                                                      item.ruleType === 'SAFETY_GATE'
                                                        ? 'red'
                                                        : item.ruleType === 'INSPECTION_POINT'
                                                          ? 'blue'
                                                          : 'teal'
                                                    }
                                                  >
                                                    {t(
                                                      `configuration.ruleTypes.${item.ruleType}`,
                                                      item.ruleType,
                                                    )}
                                                  </Badge>
                                                  {scoreWeight != null && (
                                                    <Badge size="xs" variant="outline">
                                                      {t('configuration.ruleWeight', {
                                                        weight: scoreWeight,
                                                      })}
                                                    </Badge>
                                                  )}
                                                </Group>
                                                <Text size="xs" c="dimmed" truncate>
                                                  {item.ruleKey}
                                                  {item.prompt ? ` · ${item.prompt}` : ''}
                                                </Text>
                                              </Stack>

                                              {writable &&
                                                capabilities.canWriteRule(item.organizationId) && (
                                                  <Button
                                                    size="xs"
                                                    variant={isRuleSelected ? 'filled' : 'light'}
                                                    onClick={() => chooseRule(item, section)}
                                                  >
                                                    {t('configuration.editRule')}
                                                  </Button>
                                                )}
                                            </Group>
                                          </Paper>
                                        );
                                      })
                                    )}

                                    {writable && (
                                      <Group gap="xs" mt={4}>
                                        <Button
                                          size="xs"
                                          variant="light"
                                          leftSection={<LinkIcon className="h-3.5 w-3.5" />}
                                          onClick={() => {
                                            if (editing !== section.id) choose(section);
                                            setModalSection(section);
                                            setLinkModalOpen(true);
                                          }}
                                        >
                                          {t('configuration.linkFromCatalog', 'Link from Catalog')}
                                        </Button>
                                        <Button
                                          size="xs"
                                          variant="light"
                                          leftSection={<PlusIcon className="h-3.5 w-3.5" />}
                                          onClick={() => chooseRule('new', section)}
                                        >
                                          {t('configuration.addRule')}
                                        </Button>
                                      </Group>
                                    )}
                                  </Stack>
                                </Stack>
                              </Card>
                            );
                          })}
                      </Stack>
                    </Grid.Col>

                    <Grid.Col span={{ base: 12, md: 7 }}>
                      {editing == null && !rule && (
                        <Paper withBorder p="xl" radius="md" ta="center">
                          <Stack align="center" gap="xs">
                            <Title order={3}>
                              {t('configuration.configurationInspector', 'Configuration Inspector')}
                            </Title>
                            <Text c="dimmed" size="sm">
                              {t(
                                'configuration.selectToInspect',
                                'Select a section or rule from the tree on the left to view and edit its details.',
                              )}
                            </Text>
                          </Stack>
                        </Paper>
                      )}

                      {writable && editing != null && rule && (
                        <Paper withBorder p="md" radius="md">
                          <Stack gap="md">
                            <Group justify="space-between" align="center">
                              <Group gap="xs">
                                <Title order={3}>
                                  {rule === 'new'
                                    ? t('configuration.addRule')
                                    : `${t('configuration.ruleInspector', 'Rule Inspector')}: ${rule.displayName}`}
                                </Title>
                                <Badge
                                  color={
                                    ruleType === 'SAFETY_GATE'
                                      ? 'red'
                                      : ruleType === 'INSPECTION_POINT'
                                        ? 'blue'
                                        : 'teal'
                                  }
                                >
                                  {t(`configuration.ruleTypes.${ruleType}`, ruleType)}
                                </Badge>
                              </Group>
                              <Button
                                variant="subtle"
                                size="xs"
                                onClick={() => {
                                  if (
                                    (dirty || createdRuleId) &&
                                    !window.confirm(t('configuration.discard'))
                                  )
                                    return;
                                  setRule(null);
                                  setDirty(false);
                                  setCreatedRuleId(null);
                                }}
                              >
                                {t('configuration.inspectSection', 'Back to Section')}
                              </Button>
                            </Group>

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

                            <Group justify="flex-end" gap="xs">
                              <Button
                                variant="default"
                                disabled={saving}
                                onClick={() => {
                                  if (
                                    (dirty || createdRuleId) &&
                                    !window.confirm(t('configuration.discard'))
                                  )
                                    return;
                                  setRule(null);
                                  setDirty(false);
                                  setCreatedRuleId(null);
                                  setConflicted(false);
                                }}
                              >
                                {t('cancel')}
                              </Button>
                            </Group>
                          </Stack>
                        </Paper>
                      )}

                      {writable && editing != null && !rule && currentEditingSection && (
                        <Paper withBorder p="md" radius="md">
                          <Stack gap="md">
                            <Group justify="space-between" align="center">
                              <Group gap="xs">
                                <Title order={3}>
                                  {t('configuration.sectionInspector', 'Section Inspector')}:{' '}
                                  {currentEditingSection.sortOrder}.{' '}
                                  {currentEditingSection.sectionDefinitionKey}
                                </Title>
                                {currentEditingSection.required && (
                                  <Badge color="blue">{t('configuration.required')}</Badge>
                                )}
                              </Group>
                              <Group gap="xs">
                                <Button
                                  color="red"
                                  variant="subtle"
                                  size="xs"
                                  disabled={saving || deletingSection}
                                  onClick={() => setSectionToDelete(currentEditingSection)}
                                >
                                  {t('configuration.removeSection', 'Remove section')}
                                </Button>
                                <Button
                                  variant="subtle"
                                  size="xs"
                                  onClick={() => {
                                    if (dirty && !window.confirm(t('configuration.discard'))) return;
                                    setEditing(null);
                                    setDirty(false);
                                  }}
                                >
                                  {t('configuration.closeInspector', 'Close')}
                                </Button>
                              </Group>
                            </Group>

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
                                definitions.data?.find(
                                  (d) => d.key === currentEditingSection.sectionDefinitionKey,
                                )?.phaseType
                              }
                              conflicted={conflicted}
                              dirty={dirty}
                              saving={saving}
                              setDirty={setDirty}
                              onSave={() => void save()}
                              onOpenLinkModal={() => {
                                setModalSection(currentEditingSection);
                                setLinkModalOpen(true);
                              }}
                            />

                            <Group justify="flex-end" gap="xs">
                              <Button
                                variant="default"
                                disabled={saving}
                                onClick={() => {
                                  if (dirty && !window.confirm(t('configuration.discard'))) return;
                                  setEditing(null);
                                  setDirty(false);
                                  setConflicted(false);
                                }}
                              >
                                {t('cancel')}
                              </Button>
                            </Group>
                          </Stack>
                        </Paper>
                      )}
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
            opened={deleteModalOpen}
            onClose={() => setDeleteModalOpen(false)}
            title={t('configuration.deleteDraftTitle', 'Delete Draft Configuration')}
            centered
          >
            <Stack gap="md">
              <Text size="sm">
                {t(
                  'configuration.deleteDraftConfirm',
                  'Are you sure you want to delete this draft configuration version? All uncommitted sections and rule changes in this draft will be permanently removed. This action cannot be undone.',
                )}
              </Text>
              <Group justify="flex-end" gap="sm">
                <Button
                  variant="default"
                  onClick={() => setDeleteModalOpen(false)}
                  disabled={deleting}
                >
                  {t('cancel', 'Cancel')}
                </Button>
                <Button color="red" loading={deleting} onClick={() => void handleDeleteDraft()}>
                  {t('delete', 'Delete')}
                </Button>
              </Group>
            </Stack>
          </Modal>
        )}
        {writable && result.data && (
          <Modal
            opened={sectionToDelete != null}
            onClose={() => setSectionToDelete(null)}
            title={t('configuration.deleteSectionTitle', 'Remove Section')}
            centered
          >
            <Stack gap="md">
              <Text size="sm">
                {t(
                  'configuration.deleteSectionConfirm',
                  'Are you sure you want to remove this section from the draft configuration? The section and its rule associations will be removed from this draft.',
                )}
              </Text>
              <Group justify="flex-end" gap="sm">
                <Button
                  variant="default"
                  onClick={() => setSectionToDelete(null)}
                  disabled={deletingSection}
                >
                  {t('cancel', 'Cancel')}
                </Button>
                <Button
                  color="red"
                  loading={deletingSection}
                  onClick={() => void handleDeleteSection()}
                >
                  {t('delete', 'Delete')}
                </Button>
              </Group>
            </Stack>
          </Modal>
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
                toast.success(
                  t('configuration.versionPublished', 'Version published successfully.'),
                );
                navigate(
                  `/configurations/versions/${result.data?.version.id}${params.toString() ? `?${params}` : ''}`,
                );
              }}
            />
          </Modal>
        )}
        {writable && result.data && modalSection && (
          <LinkCatalogRuleModal
            opened={linkModalOpen}
            onClose={() => {
              setLinkModalOpen(false);
              setModalSection(null);
            }}
            sectionTitle={`${modalSection.sortOrder}. ${modalSection.sectionDefinitionKey}`}
            sectionPhaseType={
              definitions.data?.find((d) => d.key === modalSection.sectionDefinitionKey)?.phaseType
            }
            catalogRules={catalog.data ?? []}
            alreadyLinkedRuleIds={ruleIds}
            effectiveFamilyId={effectiveFamilyId}
            scopeType={result.data.set?.scopeType}
            organizationId={result.data.set?.organizationId}
            onLinkRule={handleLinkRuleFromModal}
          />
        )}
      </Stack>
    </Container>
  );
}
