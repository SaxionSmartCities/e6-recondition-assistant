import { useCallback, useMemo, useState } from 'react';
import { Alert, Container, Grid, Stack } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';
import type {
  ConfigurationVersionRead,
  WorkflowPreviewCreated,
  WorkflowPreviewEvent,
  WorkflowPreviewState,
} from '@api/model';
import { useAuth } from '../../../context/useAuth';
import { appServerApi } from '../../../services/api';
import { configurationSets } from '../../../services/configurations.service';
import { deviceTypesService } from '../../../services/device-types.service';
import { usersService } from '../../../services/users.service';
import { useRequest } from '../hooks/useRequest';
import { PreviewHeader } from './components/PreviewHeader';
import { PreviewProgressTree } from './components/PreviewProgressTree';
import { PreviewExecutionStage } from './components/PreviewExecutionStage';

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
              return [set.id, [] as ConfigurationVersionRead[]] as [
                number,
                ConfigurationVersionRead[],
              ];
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
    const filtered = types.filter((item) => item.id != null && configuredTypeIds.has(item.id));
    return configuredTypeIds.size > 0 ? filtered : types.filter((item) => item.id != null);
  }, [types, configuredTypeIds]);

  const applicableSets = useMemo(() => {
    if (!selectedType || !sets.length) return [];
    return sets.filter((s) => {
      const matchesType =
        s.deviceTypeId === selectedType.id ||
        (selectedType.deviceFamilyId != null && s.deviceFamilyId === selectedType.deviceFamilyId);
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
  const previous = Boolean(
    preview &&
    cursor &&
    preview.snapshot.sections
      .flatMap((s) => s.rules.map((r) => `${s.occurrenceId}:${r.ruleId}`))
      .indexOf(`${cursor.occurrenceId}:${cursor.ruleId}`) > 0,
  );

  const displayError = error || (referencesReq.error ? 'loadError' : '');

  return (
    <Container size="xl" ml={0} py="lg">
      <Stack gap="lg">
        <PreviewHeader
          identity={identity}
          ownOrg={ownOrg}
          displayError={displayError}
          loadErrorDetail={Boolean(referencesReq.error)}
          onRetry={() => {
            setError('');
            void referencesReq.reload();
          }}
          selectedType={selectedType}
          typeId={typeId}
          onTypeChange={updateType}
          availableTypes={availableTypes}
          selectedVersion={selectedVersion}
          versionId={versionId}
          onVersionChange={updateVersion}
          availableVersions={availableVersions}
          applicableSets={applicableSets}
          busy={busy}
          hasPreview={Boolean(preview)}
          onStart={() => void start()}
        />

        {preview && state && (
          <Grid gutter="lg" align="flex-start">
            <Grid.Col span={{ base: 12, md: 6, lg: 6 }}>
              <PreviewProgressTree
                snapshot={preview.snapshot}
                state={state}
                eventCount={events.length}
              />
            </Grid.Col>
            <Grid.Col span={{ base: 12, md: 6, lg: 6 }}>
              <PreviewExecutionStage
                preview={preview}
                state={state}
                section={section}
                rule={rule}
                cursor={cursor}
                previous={previous}
                busy={busy}
                onApply={apply}
              />
            </Grid.Col>
          </Grid>
        )}
      </Stack>
    </Container>
  );
}
