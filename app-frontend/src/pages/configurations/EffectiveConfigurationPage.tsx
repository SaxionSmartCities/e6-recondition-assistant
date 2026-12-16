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
import { useAuth } from '../../context/useAuth';
import { appServerApi } from '../../services/api';
import { deviceTypesService } from '../../services/device-types.service';
import { usersService } from '../../services/users.service';
import { useRequest } from './useRequest';
import { EffectiveSectionsViewer } from './EffectiveSectionsViewer';

export default function EffectiveConfigurationPage() {
  const { user } = useAuth();
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const typeId = params.get('type') ?? '';
  const organizationId = params.get('organization') ?? '';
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
      ]).then(([types, organizations, identity]) => ({ types, organizations, identity })),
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
  const ready = !!selectedType && (admin ? !!selectedOrganization : !!ownOrganization?.id);
  const key = `${typeId}:${admin ? organizationId : (ownOrganization?.id ?? '')}`;

  const selectedTypeId = selectedType?.id;
  const selectedOrgId = admin ? selectedOrganization?.id : undefined;

  const loadResult = useCallback(
    () =>
      deviceTypesService
        .getEffectiveConfiguration(selectedTypeId!, selectedOrgId)
        .then((value) => ({ key, value })),
    [selectedTypeId, selectedOrgId, key],
  );
  const resultReq = useRequest(loadResult, ready && !!selectedTypeId);
  const result = resultReq.data;
  const loadingResult = resultReq.loading;
  const resultError = resultReq.error;

  function update(name: string, value: string | null) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (value) next.set(name, value);
      else next.delete(name);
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
                to={`/configurations/preview?type=${selectedTypeId}`}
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
              onChange={(value) => update('type', value)}
              data={(references?.types ?? [])
                .filter((item) => item.id != null)
                .map((item) => ({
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
                onChange={(value) => update('organization', value)}
                data={(references?.organizations ?? [])
                  .filter((item) => item.id != null)
                  .map((item) => ({
                    value: String(item.id),
                    label: item.displayName ?? String(item.id),
                  }))}
                style={{ minWidth: 260, flex: 1 }}
              />
            )}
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
            {references.types.length === 0 ? (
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
