import { useCallback, useMemo, useState } from 'react';
import {
  Alert,
  Button,
  Container,
  Group,
  Paper,
  Select,
  Stack,
  Text,
  Textarea,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';
import type {
  ConfigurationVersionRead,
  WorkflowPreviewCreated,
  WorkflowPreviewEvent,
  WorkflowPreviewState,
} from '@api/model';
import { useAuth } from '../../context/useAuth';
import { appServerApi } from '../../services/api';
import { configurationSets } from '../../services/configurations.service';
import { deviceTypesService } from '../../services/device-types.service';
import { usersService } from '../../services/users.service';
import { useRequest } from './useRequest';

interface PreviewReviewPanelProps {
  cursor: WorkflowPreviewState['cursor'];
  busy: boolean;
  onApply: (event: WorkflowPreviewEvent) => Promise<void>;
}

function PreviewReviewPanel({ cursor, busy, onApply }: PreviewReviewPanelProps) {
  const { t } = useTranslation();
  const [justification, setJustification] = useState('');

  if (!cursor) return null;

  return (
    <>
      <Textarea
        label={t('preview.justification')}
        maxLength={4096}
        value={justification}
        onChange={(e) => setJustification(e.currentTarget.value)}
      />
      <Group>
        {(['RESUME', 'REPAIR', 'SCRAP_DEVICE', 'TERMINATE'] as const).map((decision) => (
          <Button
            key={decision}
            disabled={busy || !justification.trim()}
            onClick={() =>
              void onApply({
                type: 'REVIEW',
                cursor,
                decision,
                justification: justification.trim(),
              })
            }
          >
            {t(`preview.values.${decision}`)}
          </Button>
        ))}
      </Group>
    </>
  );
}

interface PreviewRepairPanelProps {
  cursor: WorkflowPreviewState['cursor'];
  busy: boolean;
  onApply: (event: WorkflowPreviewEvent) => Promise<void>;
}

function PreviewRepairPanel({ cursor, busy, onApply }: PreviewRepairPanelProps) {
  const { t } = useTranslation();
  const [justification, setJustification] = useState('');

  if (!cursor) return null;

  return (
    <Stack gap="xs">
      <Title order={3}>{t('preview.repairTitle')}</Title>
      <Textarea
        label={t('preview.repairJustification')}
        maxLength={4096}
        value={justification}
        onChange={(e) => setJustification(e.currentTarget.value)}
      />
      <Group>
        <Button
          disabled={busy || !justification.trim()}
          onClick={() =>
            void onApply({
              type: 'REPAIR_DECISION',
              cursor,
              repairDecision: 'REPAIR_DONE',
              justification: justification.trim(),
            })
          }
        >
          {t('preview.repairDone')}
        </Button>
        <Button
          disabled={busy || !justification.trim()}
          onClick={() =>
            void onApply({
              type: 'REPAIR_DECISION',
              cursor,
              repairDecision: 'HOLD',
              justification: justification.trim(),
            })
          }
        >
          {t('preview.repairHold')}
        </Button>
        <Button
          color="red"
          disabled={busy || !justification.trim()}
          onClick={() =>
            void onApply({
              type: 'REPAIR_DECISION',
              cursor,
              repairDecision: 'SCRAP_DEVICE',
              justification: justification.trim(),
            })
          }
        >
          {t('preview.repairScrap')}
        </Button>
      </Group>
    </Stack>
  );
}

export default function WorkflowPreviewPage() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const allowed = !!user && (user.hasRole('supervisor') || user.hasRole('administrator'));
  const [params, setParams] = useSearchParams();

  const [preview, setPreview] = useState<WorkflowPreviewCreated>();
  const [state, setState] = useState<WorkflowPreviewState>();
  const [events, setEvents] = useState<WorkflowPreviewEvent[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<'' | 'loadError' | 'startError' | 'actionError'>('');

  const loadReferences = useCallback(
    () =>
      Promise.all([
        usersService.whoAmI(),
        deviceTypesService.searchDeviceTypes(),
        configurationSets
          .listConfigurationSets()
          .then((response) => response.data ?? [])
          .catch(() => []),
      ]).then(async ([me, list, sets]) => {
        const versionEntries = await Promise.all(
          sets.map(async (set) => {
            try {
              const res = await configurationSets.listConfigurationVersions(set.id);
              return [set.id, res.data ?? []] as [number, ConfigurationVersionRead[]];
            } catch {
              return [set.id, [] as ConfigurationVersionRead[]] as [number, ConfigurationVersionRead[]];
            }
          }),
        );
        const versionsPerSet = new Map<number, ConfigurationVersionRead[]>(versionEntries);
        return { identity: me, types: list, sets, versionsPerSet };
      }),
    [],
  );

  const referencesReq = useRequest(loadReferences, allowed);
  const references = referencesReq.data;
  const identity = references?.identity;
  const types = useMemo(() => references?.types ?? [], [references?.types]);
  const sets = useMemo(() => references?.sets ?? [], [references?.sets]);
  const versionsPerSet = references?.versionsPerSet;

  const rawType = params.get('type') ?? params.get('deviceType') ?? '';
  const rawVersion = params.get('version') ?? '';
  const familyParam = params.get('deviceFamily') ?? '';

  const typeFromFamily = useMemo(() => {
    if (rawType || !familyParam || !types.length) return '';
    const match = types.find((t) => t.id != null && t.deviceFamilyId === Number(familyParam));
    return match?.id != null ? String(match.id) : '';
  }, [rawType, familyParam, types]);

  const typeId = rawType || typeFromFamily;
  const versionId = rawVersion;

  const effectiveOrgId = identity?.organization?.id;
  const ownOrg = identity?.status === 'ACTIVE' && effectiveOrgId != null;

  const selectedType = useMemo(
    () => types.find((type) => type.id != null && String(type.id) === typeId),
    [types, typeId],
  );

  const configuredTypeIds = useMemo(() => {
    const ids = new Set<number>();
    if (!sets.length || !versionsPerSet) return ids;
    const setsWithVersions = sets.filter((s) => {
      const vs = versionsPerSet.get(s.id);
      if (!vs || vs.length === 0) return false;
      if (effectiveOrgId != null) {
        return (
          s.scopeType === 'GLOBAL' ||
          s.organizationId == null ||
          s.organizationId === effectiveOrgId
        );
      }
      return true;
    });
    for (const s of setsWithVersions) {
      if (s.deviceTypeId != null) {
        ids.add(s.deviceTypeId);
      }
      if (s.deviceFamilyId != null && types) {
        for (const t of types) {
          if (t.id != null && t.deviceFamilyId === s.deviceFamilyId) {
            ids.add(t.id);
          }
        }
      }
    }
    return ids;
  }, [sets, versionsPerSet, effectiveOrgId, types]);

  const availableTypes = useMemo(() => {
    const filtered = types.filter(
      (item) => item.id != null && configuredTypeIds.has(item.id),
    );
    return configuredTypeIds.size > 0 ? filtered : types.filter((item) => item.id != null);
  }, [types, configuredTypeIds]);

  const applicableSets = useMemo(() => {
    if (!selectedType || !sets.length) return [];
    return sets.filter((s) => {
      const matchesType =
        s.deviceTypeId === selectedType.id ||
        (selectedType.deviceFamilyId != null &&
          s.deviceFamilyId === selectedType.deviceFamilyId);
      if (!matchesType) return false;
      if (effectiveOrgId != null) {
        return (
          s.scopeType === 'GLOBAL' ||
          s.organizationId == null ||
          s.organizationId === effectiveOrgId
        );
      }
      return true;
    });
  }, [selectedType, sets, effectiveOrgId]);

  const availableVersions = useMemo(() => {
    if (!versionsPerSet) return [];
    const result: Array<{
      id: number;
      versionNumber: number;
      status: string;
      setName: string;
      setId: number;
    }> = [];
    for (const s of applicableSets) {
      const vs = versionsPerSet.get(s.id) ?? [];
      for (const v of vs) {
        result.push({
          id: v.id,
          versionNumber: v.versionNumber,
          status: v.status,
          setName: s.displayName,
          setId: s.id,
        });
      }
    }
    return result.sort((a, b) => b.versionNumber - a.versionNumber);
  }, [applicableSets, versionsPerSet]);

  const selectedVersion = useMemo(
    () => availableVersions.find((item) => String(item.id) === versionId),
    [availableVersions, versionId],
  );

  function updateType(value: string | null) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (value) next.set('type', value);
      else next.delete('type');
      next.delete('deviceType');
      next.delete('deviceFamily');
      next.delete('version');
      return next;
    });
    setPreview(undefined);
    setState(undefined);
    setEvents([]);
    setError('');
  }

  function updateVersion(value: string | null) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (value) next.set('version', value);
      else next.delete('version');
      return next;
    });
    setPreview(undefined);
    setState(undefined);
    setEvents([]);
    setError('');
  }

  async function start() {
    if (!typeId || busy) return;
    setBusy(true);
    setError('');
    setPreview(undefined);
    setState(undefined);
    setEvents([]);
    try {
      const result = (await appServerApi.workflowPreviews.createWorkflowPreview(Number(typeId)))
        .data;
      setPreview(result);
      setState(result.state);
    } catch {
      setError('startError');
    } finally {
      setBusy(false);
    }
  }

  async function apply(event: WorkflowPreviewEvent) {
    if (!preview || busy) return;
    const next = [...events, event];
    setBusy(true);
    setError('');
    try {
      const result = (
        await appServerApi.workflowPreviews.replayWorkflowPreview({
          token: preview.token,
          events: next,
        })
      ).data;
      setEvents(next);
      setState(result);
    } catch {
      setError('actionError');
    } finally {
      setBusy(false);
    }
  }

  if (!user) return null;
  if (!allowed)
    return (
      <Container>
        <Alert role="alert">{t('preview.accessDenied')}</Alert>
      </Container>
    );

  const section = preview?.snapshot.sections.find(
    (s) => s.occurrenceId === state?.cursor?.occurrenceId,
  );
  const rule = section?.rules.find((r) => r.ruleId === state?.cursor?.ruleId);
  const cursor = state?.cursor;
  const previous =
    preview &&
    cursor &&
    preview.snapshot.sections
      .flatMap((s) => s.rules.map((r) => `${s.occurrenceId}:${r.ruleId}`))
      .indexOf(`${cursor.occurrenceId}:${cursor.ruleId}`) > 0;

  const displayError = error || (referencesReq.error ? 'loadError' : '');

  return (
    <Container size="lg" ml={0} py="lg">
      <Stack>
        <Title order={1}>{t('preview.title')}</Title>
        <Text>{t('preview.description')}</Text>
        {displayError && (
          <Alert color="red" role="alert">
            {t(`preview.${displayError}`)}{' '}
            {!!referencesReq.error && !identity && (
              <Button
                onClick={() => {
                  setError('');
                  void referencesReq.reload();
                }}
              >
                {t('preview.retry')}
              </Button>
            )}
          </Alert>
        )}
        {identity && !ownOrg && <Alert role="alert">{t('preview.organizationRequired')}</Alert>}
        {ownOrg && (
          <>
            <Text>
              {t('preview.ownOrganization')}:{' '}
              {identity.organization?.displayName ?? identity.organization?.id}
            </Text>
            <Paper withBorder p="md" radius="md" shadow="xs">
              <Group align="end" wrap="wrap">
                <Select
                  label={t('preview.deviceType')}
                  searchable
                  clearable
                  value={selectedType ? typeId : null}
                  onChange={updateType}
                  data={availableTypes.map((type) => ({
                    value: String(type.id),
                    label: type.displayName ?? String(type.id),
                  }))}
                  style={{ minWidth: 260, flex: 1 }}
                  disabled={busy}
                />
                <Select
                  label={t('preview.version')}
                  placeholder={t('preview.selectVersion')}
                  searchable
                  clearable
                  disabled={!selectedType || availableVersions.length === 0 || busy}
                  value={selectedVersion ? versionId : null}
                  onChange={updateVersion}
                  data={availableVersions.map((item) => ({
                    value: String(item.id),
                    label:
                      applicableSets.length > 1
                        ? `${item.setName} - Version ${item.versionNumber} (${item.status})`
                        : `Version ${item.versionNumber} (${item.status})`,
                  }))}
                  style={{ minWidth: 220, flex: 1 }}
                />
                <Button onClick={() => void start()} disabled={!typeId || busy}>
                  {t(preview ? 'preview.restart' : 'preview.start')}
                </Button>
              </Group>
            </Paper>
          </>
        )}
        {preview && state && (
          <>
            <Title order={2}>{t('preview.provenance')}</Title>
            {preview.snapshot.sourceConfigurations.map((source) => (
              <Text key={source.id}>
                {source.configurationSet.displayName}: {source.versionNumber}
              </Text>
            ))}
            <Text>
              {t('preview.status')}:{' '}
              {t(`preview.values.${state.status}`, { defaultValue: state.status })}
            </Text>
            {state.priority && (
              <Text>
                {t('preview.priority')}:{' '}
                {t(`preview.values.${state.priority}`, { defaultValue: state.priority })}
              </Text>
            )}
            {state.intendedDisposition && (
              <Text>
                {t('preview.disposition')}:{' '}
                {t(`preview.values.${state.intendedDisposition}`, {
                  defaultValue: state.intendedDisposition,
                })}
              </Text>
            )}
            {state.handlingInstructions && (
              <Alert color="orange" title={t('preview.handlingInstructions')}>
                {state.handlingInstructions}
              </Alert>
            )}
            {section && rule && (
              <>
                <Title order={2}>
                  {t('preview.currentRule')}: {rule.displayName}
                </Title>
                <Text>
                  {t('preview.section')}: {section.displayName} (
                  {t(`preview.values.${section.phase}`, { defaultValue: section.phase })})
                </Text>
                <Text>
                  {t('preview.ruleType')}:{' '}
                  {t(`preview.values.${rule.type}`, { defaultValue: rule.type })}
                </Text>
                {rule.instructions && <Text>{rule.instructions}</Text>}
                {rule.handlingInstructions && !state.handlingInstructions && (
                  <Text c="orange" fw={500}>
                    {t('preview.handlingInstructions')}: {rule.handlingInstructions}
                  </Text>
                )}
                {rule.scrapOnFailure && (
                  <Text c="dimmed" size="sm">
                    {t('preview.directScrapNotice')}
                  </Text>
                )}
              </>
            )}
            <Title order={2}>{t('preview.outcomes')}</Title>
            {preview.snapshot.sections.map((s, i) => (
              <div key={s.occurrenceId}>
                <Text fw={600}>{s.displayName}</Text>
                {s.rules.map((r, j) => (
                  <Text key={r.ruleId}>
                    {r.displayName}:{' '}
                    {state.outcomes[i]?.[j]
                      ? t(`preview.values.${state.outcomes[i][j]}`, {
                          defaultValue: state.outcomes[i][j] ?? '',
                        })
                      : t('preview.notAnswered')}
                  </Text>
                ))}
                {state.scores[i] && (
                  <Text>
                    {t('preview.score')}: {state.scores[i]?.numerator} /{' '}
                    {state.scores[i]?.denominator}
                  </Text>
                )}
              </div>
            ))}
            {cursor && state.status === 'IN_PROGRESS' && (
              <Group>
                {rule?.type === 'SAFETY_GATE' ? (
                  rule.hazardousAnswer === 'YES' || rule.hazardousAnswer === 'NO' ? (
                    (['YES', 'NO'] as const).map((answer) => (
                      <Button
                        key={answer}
                        disabled={busy}
                        onClick={() =>
                          void apply({
                            type: 'ANSWER',
                            cursor,
                            outcome: answer === rule.hazardousAnswer ? 'FAIL' : 'PASS',
                          })
                        }
                      >
                        {t(`preview.values.${answer}`)}
                      </Button>
                    ))
                  ) : (
                    <Alert role="alert">{t('preview.missingHazardousAnswer')}</Alert>
                  )
                ) : (
                  rule &&
                  (['PASS', 'FAIL'] as const).map((outcome) => (
                    <Button
                      key={outcome}
                      disabled={busy}
                      onClick={() => void apply({ type: 'ANSWER', cursor, outcome })}
                    >
                      {t(`preview.values.${outcome}`)}
                    </Button>
                  ))
                )}
                {(['TECH_REVIEW', 'HOLD', 'GO_BACK'] as const).map((command) => (
                  <Button
                    key={command}
                    disabled={busy || (command === 'GO_BACK' && !previous)}
                    onClick={() => void apply({ type: 'COMMAND', cursor, command })}
                  >
                    {t(`preview.values.${command}`)}
                  </Button>
                ))}
              </Group>
            )}
            {cursor && state.status === 'ON_HOLD' && (
              <Button
                disabled={busy}
                onClick={() => void apply({ type: 'COMMAND', cursor, command: 'RESUME' })}
              >
                {t('preview.values.RESUME')}
              </Button>
            )}
            {cursor && state.status === 'ESCALATED' && (
              <PreviewReviewPanel
                key={`${cursor.occurrenceId}:${cursor.ruleId}`}
                cursor={cursor}
                busy={busy}
                onApply={apply}
              />
            )}
            {cursor && state.status === 'IN_REPAIR' && (
              <PreviewRepairPanel
                key={`${cursor.occurrenceId}:${cursor.ruleId}`}
                cursor={cursor}
                busy={busy}
                onApply={apply}
              />
            )}
            {cursor && state.status === 'REPAIRED' && (
              <Group>
                <Button
                  disabled={busy}
                  onClick={() => void apply({ type: 'COMMAND', cursor, command: 'RESUME' })}
                >
                  {t('preview.resumeWorkflow')}
                </Button>
              </Group>
            )}
            {cursor && state.status === 'PENDING_EVIDENCE' && (
              <Stack gap="xs">
                <Title order={3}>{t('preview.evidenceTitle')}</Title>
                <Group>
                  <Button
                    disabled={busy}
                    onClick={() =>
                      void apply({ type: 'RESOLVE_EVIDENCE', cursor, evidenceAction: 'ATTACH' })
                    }
                  >
                    {t('preview.simulateAttach')}
                  </Button>
                  <Button
                    variant="outline"
                    disabled={busy}
                    onClick={() =>
                      void apply({ type: 'RESOLVE_EVIDENCE', cursor, evidenceAction: 'WAIVE' })
                    }
                  >
                    {t('preview.simulateWaive')}
                  </Button>
                </Group>
              </Stack>
            )}
            <Text>{t('preview.acceptedEvents', { count: events.length })}</Text>
          </>
        )}
      </Stack>
    </Container>
  );
}
