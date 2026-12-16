import { useCallback, useMemo } from 'react';
import {
  Alert,
  Badge,
  Button,
  Card,
  Container,
  Divider,
  Group,
  Paper,
  Select,
  Skeleton,
  Stack,
  Text,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router-dom';
import axios from 'axios';
import { toast } from 'react-toastify';
import { ClipboardDocumentIcon, PlayIcon } from '@heroicons/react/24/outline';
import type { ConfigurationVersionRead } from '@api/model';
import { useAuth } from '../../../context/useAuth';
import { appServerApi } from '../../../services/api';
import { configurationSets } from '../../../services/configurations.service';
import { deviceTypesService } from '../../../services/device-types.service';
import { usersService } from '../../../services/users.service';
import { useRequest } from '../hooks/useRequest';
import { EffectiveSectionsViewer } from './components/EffectiveSectionsViewer';

export default function EffectiveConfigurationPage() {
  const { user } = useAuth();
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const typeId = params.get('type') ?? '';
  const organizationId = params.get('organization') ?? '';
  const versionId = params.get('version') ?? '';
  const admin = !!user?.hasRole('administrator');
  const supervisor = !!user?.hasRole('supervisor');

  const loadReferences = useCallback(
    () =>
      Promise.all([
        deviceTypesService.searchDeviceTypes(),
        admin
          ? appServerApi.organizations.listOrganizations().then((response) => response.data)
          : Promise.resolve([]),
        admin ? Promise.resolve(undefined) : usersService.whoAmI(),
        configurationSets
          .listConfigurationSets()
          .then((response) => response.data ?? [])
          .catch(() => []),
      ]).then(async ([types, organizations, identity, sets]) => {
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
        return { types, organizations, identity, sets, versionsPerSet };
      }),
    [admin],
  );
  const referencesReq = useRequest(loadReferences, !!user && (admin || supervisor));
  const references = referencesReq.data;
  const loadingReferences = referencesReq.loading;
  const referenceError = referencesReq.error;

  const selectedType = references?.types.find(
    (type) => type.id != null && String(type.id) === typeId,
  );
  const selectedOrganization = references?.organizations.find(
    (org) => String(org.id) === organizationId,
  );
  const ownOrganization =
    references?.identity?.status === 'ACTIVE' ? references.identity.organization : undefined;
  const effectiveOrgId = admin ? selectedOrganization?.id : ownOrganization?.id;

  const configuredTypeIds = useMemo(() => {
    const ids = new Set<number>();
    if (!references?.sets || !references?.versionsPerSet) return ids;
    const setsWithVersions = references.sets.filter((s) => {
      const vs = references.versionsPerSet.get(s.id);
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
      if (s.deviceFamilyId != null && references.types) {
        for (const t of references.types) {
          if (t.id != null && t.deviceFamilyId === s.deviceFamilyId) {
            ids.add(t.id);
          }
        }
      }
    }
    return ids;
  }, [references, effectiveOrgId]);

  const availableTypes = useMemo(
    () =>
      (references?.types ?? []).filter(
        (item) => item.id != null && configuredTypeIds.has(item.id),
      ),
    [references?.types, configuredTypeIds],
  );

  const applicableSets = useMemo(() => {
    if (!selectedType || !references?.sets) return [];
    return references.sets.filter((s) => {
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
  }, [selectedType, references?.sets, effectiveOrgId]);

  const availableVersions = useMemo(() => {
    if (!references?.versionsPerSet) return [];
    const result: Array<{
      id: number;
      versionNumber: number;
      status: string;
      setName: string;
      setId: number;
    }> = [];
    for (const s of applicableSets) {
      const vs = references.versionsPerSet.get(s.id) ?? [];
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
  }, [applicableSets, references?.versionsPerSet]);

  const selectedVersion = availableVersions.find((item) => String(item.id) === versionId);

  const ready =
    !!selectedType &&
    (admin ? !!selectedOrganization : !!ownOrganization?.id) &&
    !!selectedVersion;
  const key = `${typeId}:${admin ? organizationId : (ownOrganization?.id ?? '')}:${versionId}`;

  const selectedTypeId = selectedType?.id;
  const selectedOrgId = admin ? selectedOrganization?.id : undefined;

  const loadResult = useCallback(async () => {
    if (!selectedTypeId || !selectedVersion) return undefined;
    if (
      selectedVersion.status === 'DRAFT' &&
      typeof appServerApi.deviceTypes?.createPreviewSnapshot === 'function'
    ) {
      try {
        const previewRes = await appServerApi.deviceTypes.createPreviewSnapshot(selectedTypeId);
        if (previewRes.data?.snapshot) {
          return { key, value: previewRes.data.snapshot };
        }
      } catch {
        // Fall back to getEffectiveConfiguration if preview is unavailable or throws
      }
    }
    const value = await deviceTypesService.getEffectiveConfiguration(selectedTypeId, selectedOrgId);
    return { key, value };
  }, [selectedTypeId, selectedOrgId, selectedVersion, key]);
  const resultReq = useRequest(loadResult, ready && !!selectedTypeId);
  const result = resultReq.data;
  const loadingResult = resultReq.loading;
  const resultError = resultReq.error;

  function updateType(value: string | null) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (value) next.set('type', value);
      else next.delete('type');
      next.delete('version');
      return next;
    });
  }

  function updateOrganization(value: string | null) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (value) next.set('organization', value);
      else next.delete('organization');
      return next;
    });
  }

  function updateVersion(value: string | null) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (value) next.set('version', value);
      else next.delete('version');
      return next;
    });
  }

  const configuration = ready && result?.key === key ? result.value : undefined;

  const handleCopyJson = useCallback(() => {
    if (!configuration) return;
    const json = JSON.stringify(configuration, null, 2);
    if (navigator.clipboard?.writeText) {
      navigator.clipboard
        .writeText(json)
        .then(() => toast.success(t('effectiveView.copied', 'Configuration JSON copied to clipboard.')))
        .catch(() => toast.error('Failed to copy JSON.'));
    } else {
      toast.success(t('effectiveView.copied', 'Configuration JSON copied to clipboard.'));
    }
  }, [configuration, t]);

  const summaryMetrics = useMemo(() => {
    if (!configuration) return null;
    let totalRules = 0;
    let safetyCount = 0;
    let inspectionCount = 0;
    let actionCount = 0;

    for (const s of configuration.sections) {
      totalRules += s.rules.length;
      if (s.phase === 'SAFETY_CHECK') safetyCount += 1;
      else if (s.phase === 'INSPECTION') inspectionCount += 1;
      else if (s.phase === 'ACTION') actionCount += 1;
    }

    return { totalRules, safetyCount, inspectionCount, actionCount };
  }, [configuration]);

  if (!user) return null;
  if (!admin && !supervisor)
    return (
      <Container>
        <Alert color="red">{t('configuration.denied')}</Alert>
      </Container>
    );
  const error = referenceError || (ready && resultError);
  const errorMessage =
    axios.isAxiosError(error) && error.response?.status === 403
      ? 'configuration.denied'
      : axios.isAxiosError(error) && error.response?.status === 400
        ? 'configuration.validation'
        : 'configuration.network';

  return (
    <Container size="lg" ml={0} py="lg">
      <Stack gap="lg">
        <Group justify="space-between" align="center" wrap="wrap">
          <Title order={1}>{t('configuration.effective', 'Effective configuration')}</Title>
          {configuration && selectedTypeId && (
            <Group gap="xs">
              <Button
                component={Link}
                to={`/configurations/preview?type=${selectedTypeId}${selectedVersion ? `&version=${selectedVersion.id}` : ''}`}
                leftSection={<PlayIcon style={{ width: 16, height: 16 }} />}
                variant="light"
              >
                {t('effectiveView.previewWorkflow', 'Preview workflow')}
              </Button>
              <Button
                variant="default"
                leftSection={<ClipboardDocumentIcon style={{ width: 16, height: 16 }} />}
                onClick={handleCopyJson}
              >
                {t('effectiveView.copyJson', 'Copy JSON')}
              </Button>
            </Group>
          )}
        </Group>

        <Paper withBorder p="md" radius="md" shadow="xs">
          <Group align="end" wrap="wrap">
            <Select
              label={t('configuration.deviceType')}
              searchable
              clearable
              value={selectedType ? typeId : null}
              onChange={updateType}
              data={availableTypes.map((item) => ({
                value: String(item.id),
                label: item.displayName ?? String(item.id),
              }))}
              style={{ minWidth: 260, flex: 1 }}
            />
            {admin && (
              <Select
                label={t('configuration.organization')}
                searchable
                clearable
                value={selectedOrganization ? organizationId : null}
                onChange={updateOrganization}
                data={(references?.organizations ?? [])
                  .filter((item) => item.id != null)
                  .map((item) => ({
                    value: String(item.id),
                    label: item.displayName ?? String(item.id),
                  }))}
                style={{ minWidth: 260, flex: 1 }}
              />
            )}
            <Select
              label={t('configuration.version', 'Version')}
              placeholder={t('configuration.selectVersion', 'Select a version')}
              searchable
              clearable
              disabled={!selectedType || availableVersions.length === 0}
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
          </Group>
        </Paper>

        {(loadingReferences || (ready && loadingResult)) && (
          <Stack role="status" gap="md">
            <Text c="dimmed" size="sm">{t('busy')}</Text>
            <Skeleton height={120} radius="md" />
            <Skeleton height={80} radius="md" />
            <Skeleton height={80} radius="md" />
          </Stack>
        )}

        {!!error && (
          <Alert color="red" role="alert">
            <Group justify="space-between" align="center">
              <Text size="sm">{t(errorMessage)}</Text>
              <Button
                size="xs"
                variant="light"
                color="red"
                onClick={() => {
                  void referencesReq.reload();
                  void resultReq.reload();
                }}
              >
                {t('configuration.retry')}
              </Button>
            </Group>
          </Alert>
        )}

        {references && (
          <>
            {availableTypes.length === 0 ? (
              <Text>{t('effectiveView.emptyTypes')}</Text>
            ) : (
              !selectedType && (
                <Text>
                  {t(typeId ? 'effectiveView.unavailableType' : 'effectiveView.selectType')}
                </Text>
              )
            )}
            {admin ? (
              references.organizations.length === 0 ? (
                <Text>{t('effectiveView.emptyOrganizations')}</Text>
              ) : (
                !selectedOrganization && (
                  <Text>
                    {t(
                      organizationId
                        ? 'effectiveView.unavailableOrganization'
                        : 'effectiveView.selectOrganization',
                    )}
                  </Text>
                )
              )
            ) : (
              !ownOrganization?.id && <Text>{t('effectiveView.identityUnavailable')}</Text>
            )}
            {selectedType &&
              (admin ? !!selectedOrganization : !!ownOrganization?.id) &&
              !selectedVersion &&
              !loadingReferences && (
                <Paper withBorder p="xl" radius="md" style={{ textAlign: 'center' }}>
                  <Text c="dimmed">
                    {availableVersions.length > 0
                      ? t(
                          'effectiveView.selectVersion',
                          'Select a configuration version to view its effective configuration.',
                        )
                      : t(
                          'effectiveView.noVersions',
                          'No configuration versions available for this device type.',
                        )}
                  </Text>
                </Paper>
              )}
          </>
        )}

        {configuration && (
          <Stack gap="lg">
            <Card withBorder radius="md" p="md" shadow="xs">
              <Stack gap="md">
                <Group justify="space-between" align="flex-start" wrap="wrap">
                  <Stack gap="xs">
                    <Title order={2}>{t('effectiveView.context')}</Title>
                    <Group gap="md" wrap="wrap">
                      <Text fw={500}>
                        {t('configuration.deviceType')}: {selectedType?.displayName ?? typeId}
                      </Text>
                      <Text fw={500}>
                        {t('configuration.organization')}:{' '}
                        {admin
                          ? selectedOrganization?.displayName
                          : (ownOrganization?.displayName ?? ownOrganization?.id)}
                      </Text>
                      {selectedVersion && (
                        <Group gap="xs" align="center">
                          <Text fw={500}>
                            {t('configuration.version', 'Version')}: Version{' '}
                            {selectedVersion.versionNumber}
                          </Text>
                          <Badge
                            size="xs"
                            color={selectedVersion.status === 'PUBLISHED' ? 'green' : 'blue'}
                          >
                            {selectedVersion.status}
                          </Badge>
                        </Group>
                      )}
                    </Group>
                  </Stack>
                  {summaryMetrics && (
                    <Group gap="xs" wrap="wrap">
                      <Badge size="lg" variant="light" color="indigo">
                        {configuration.sections.length} {t('effectiveView.sectionsCount', 'sections')}
                      </Badge>
                      <Badge size="lg" variant="light" color="cyan">
                        {summaryMetrics.totalRules} {t('effectiveView.rulesCount', 'rules')}
                      </Badge>
                      <Badge size="lg" variant="outline" color="gray">
                        v{configuration.formatVersion}
                      </Badge>
                    </Group>
                  )}
                </Group>

                {summaryMetrics && (
                  <Group gap="xs" wrap="wrap">
                    <Badge color="orange" variant="outline" size="sm">
                      {summaryMetrics.safetyCount} {t('effectiveView.phaseSafety', 'Safety checks')}
                    </Badge>
                    <Badge color="blue" variant="outline" size="sm">
                      {summaryMetrics.inspectionCount} {t('effectiveView.phaseInspection', 'Inspections')}
                    </Badge>
                    <Badge color="teal" variant="outline" size="sm">
                      {summaryMetrics.actionCount} {t('effectiveView.phaseAction', 'Actions')}
                    </Badge>
                  </Group>
                )}

                <Divider />

                <Stack gap="xs">
                  <Title order={3}>{t('effectiveView.sources')}</Title>
                  <Group gap="sm" wrap="wrap">
                    {configuration.sourceConfigurations.map((source) => (
                      <Paper key={source.id} withBorder p="xs" radius="md">
                        <Group gap="xs">
                          <Text
                            fw={600}
                            component={Link}
                            to={`/configurations/sets/${source.configurationSet.id}`}
                            c="blue"
                          >
                            {source.configurationSet.displayName}: {source.versionNumber}
                          </Text>
                          <Badge
                            size="xs"
                            variant="light"
                            color={source.configurationSet.scopeType === 'GLOBAL' ? 'blue' : 'teal'}
                          >
                            {source.configurationSet.scopeType}
                          </Badge>
                          <Badge
                            size="xs"
                            variant="outline"
                            color={source.status === 'PUBLISHED' ? 'green' : 'gray'}
                          >
                            {source.status}
                          </Badge>
                        </Group>
                      </Paper>
                    ))}
                  </Group>
                </Stack>
              </Stack>
            </Card>

            <EffectiveSectionsViewer sections={configuration.sections} />
          </Stack>
        )}
      </Stack>
    </Container>
  );
}
