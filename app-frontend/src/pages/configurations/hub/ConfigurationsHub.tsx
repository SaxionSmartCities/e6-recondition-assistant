import { useCallback, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ActionIcon,
  Badge,
  Button,
  Card,
  Container,
  Group,
  Select,
  Stack,
  Table,
  Text,
  TextInput,
  Title,
  Tooltip,
} from '@mantine/core';
import {
  ArrowTopRightOnSquareIcon,
  EyeIcon,
  MagnifyingGlassIcon,
  PencilSquareIcon,
  PlusIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type {
  ConfigurationSetRead,
  ConfigurationVersionRead,
  DeviceFamily,
  DeviceType,
} from '@api/model';
import { useAuth } from '../../../context/useAuth';
import { configurationSets } from '../../../services/configurations.service';
import { deviceTypesService } from '../../../services/device-types.service';
import { deviceFamiliesService } from '../../../services/device-families.service';
import { useRequest } from '../hooks/useRequest';
import { useCapabilities } from '../hooks/useCapabilities';
import { Message } from '../utils/errorHandling';
import { NewConfigurationModal } from '../components/NewConfigurationModal';

interface SetWithVersions {
  set: ConfigurationSetRead;
  versions: ConfigurationVersionRead[];
  publishedVersion?: ConfigurationVersionRead;
  draftVersion?: ConfigurationVersionRead;
  lastDate?: string;
}

export function ConfigurationsHub() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const navigate = useNavigate();
  const capabilities = useCapabilities();

  const [search, setSearch] = useState('');
  const [scopeFilter, setScopeFilter] = useState<string>('ALL');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [modalOpened, setModalOpened] = useState(false);

  const loadData = useCallback(async () => {
    const [setsRes, typesRes, familiesRes] = await Promise.all([
      configurationSets.listConfigurationSets(),
      deviceTypesService.searchDeviceTypes('', undefined),
      deviceFamiliesService.searchDeviceFamilies(),
    ]);

    const sets = setsRes.data ?? [];
    const types = typesRes ?? [];
    const families = familiesRes ?? [];

    // Fetch versions for all sets in parallel
    const versionsPerSet = await Promise.all(
      sets.map(async (s) => {
        try {
          const res = await configurationSets.listConfigurationVersions(s.id);
          return { setId: s.id, versions: res.data ?? [] };
        } catch {
          return { setId: s.id, versions: [] };
        }
      }),
    );

    const versionMap = new Map<number, ConfigurationVersionRead[]>(
      versionsPerSet.map((item) => [item.setId, item.versions]),
    );

    return { sets, types, families, versionMap };
  }, []);

  const { data, loading, error, reload } = useRequest(loadData, Boolean(user));

  const typeMap = useMemo(
    () =>
      new Map<number, DeviceType>(
        (data?.types ?? [])
          .filter((t): t is DeviceType & { id: number } => t.id != null)
          .map((t) => [t.id, t]),
      ),
    [data?.types],
  );

  const familyMap = useMemo(
    () =>
      new Map<number, DeviceFamily>(
        (data?.families ?? [])
          .filter((f): f is DeviceFamily & { id: number } => f.id != null)
          .map((f) => [f.id, f]),
      ),
    [data?.families],
  );

  const setsWithVersions: SetWithVersions[] = useMemo(() => {
    if (!data?.sets) return [];
    return data.sets.map((s) => {
      const versions = data.versionMap.get(s.id) ?? [];
      const published = versions.find((v) => v.status === 'PUBLISHED');
      const draft = versions.find((v) => v.status === 'DRAFT');
      const lastDate =
        published?.effectiveFrom ||
        draft?.effectiveFrom ||
        versions[0]?.effectiveFrom ||
        undefined;
      return {
        set: s,
        versions,
        publishedVersion: published,
        draftVersion: draft,
        lastDate,
      };
    });
  }, [data]);

  const filteredSets = useMemo(() => {
    const q = search.trim().toLowerCase();
    return setsWithVersions.filter(({ set, publishedVersion, draftVersion }) => {
      // Scope filter
      if (scopeFilter === 'GLOBAL' && set.scopeType !== 'GLOBAL') return false;
      if (scopeFilter === 'ORGANIZATION' && set.scopeType !== 'ORGANIZATION') return false;

      // Status filter
      if (statusFilter === 'PUBLISHED' && !publishedVersion) return false;
      if (statusFilter === 'DRAFT' && !draftVersion) return false;
      if (statusFilter === 'NO_VERSIONS' && (publishedVersion || draftVersion)) return false;

      // Text search
      if (!q) return true;

      const setNameMatch = set.displayName.toLowerCase().includes(q);
      const targetName =
        set.deviceTypeId != null
          ? typeMap.get(set.deviceTypeId)?.displayName?.toLowerCase() ?? ''
          : set.deviceFamilyId != null
            ? familyMap.get(set.deviceFamilyId)?.displayName?.toLowerCase() ?? ''
            : '';
      const targetMatch = targetName.includes(q);
      const scopeMatch = set.scopeType.toLowerCase().includes(q);

      return setNameMatch || targetMatch || scopeMatch;
    });
  }, [setsWithVersions, search, scopeFilter, statusFilter, typeMap, familyMap]);

  return (
    <Container size="xl" ml={0} py="xl">
      <Stack gap="lg">
        {/* Header */}
        <Group justify="space-between" align="center">
          <div>
            <Title order={1}>{t('configuration.title', 'Configurations')}</Title>
            <Text c="dimmed" size="sm">
              {t(
                'configuration.hubSubtitle',
                'Manage configuration sets, active published versions, and in-progress drafts.',
              )}
            </Text>
          </div>
          {(capabilities.admin || capabilities.organizationId != null) ? (
            <Button
              leftSection={<PlusIcon style={{ width: 18, height: 18 }} />}
              onClick={() => setModalOpened(true)}
            >
              {t('configuration.newConfiguration', 'New configuration')}
            </Button>
          ) : null}
        </Group>

        {/* Search & Filters */}
        <Card withBorder p="sm" radius="md">
          <Group align="flex-end">
            <TextInput
              placeholder={t('configuration.searchConfigurations', 'Search by name or device...')}
              leftSection={<MagnifyingGlassIcon style={{ width: 16, height: 16 }} />}
              value={search}
              onChange={(e) => setSearch(e.currentTarget.value)}
              style={{ flex: 1 }}
            />
            <Select
              label={t('configuration.scope', 'Scope')}
              data={[
                { value: 'ALL', label: t('configuration.allScopes', 'All scopes') },
                { value: 'GLOBAL', label: t('configuration.globalScope', 'Global') },
                { value: 'ORGANIZATION', label: t('configuration.organizationScope', 'Organization') },
              ]}
              value={scopeFilter}
              onChange={(v) => setScopeFilter(v ?? 'ALL')}
              w={160}
            />
            <Select
              label={t('configuration.status', 'Status')}
              data={[
                { value: 'ALL', label: t('configuration.filterAll', 'All statuses') },
                { value: 'PUBLISHED', label: t('configuration.filterPublished', 'Has Published') },
                { value: 'DRAFT', label: t('configuration.filterDraft', 'Has Draft') },
                { value: 'NO_VERSIONS', label: t('configuration.filterNoVersions', 'No versions') },
              ]}
              value={statusFilter}
              onChange={(v) => setStatusFilter(v ?? 'ALL')}
              w={170}
            />
          </Group>
        </Card>

        {/* Error / Loading messages */}
        <Message error={error} retry={() => void reload()} />
        {loading ? <Text>{t('busy', 'Loading...')}</Text> : null}

        {/* Master Table */}
        {!loading ? (
          <Table.ScrollContainer minWidth={800}>
            <Table highlightOnHover verticalSpacing="sm">
              <Table.Thead>
                <Table.Tr>
                  <Table.Th>{t('configuration.name', 'Configuration set')}</Table.Th>
                  <Table.Th>{t('configuration.target', 'Target')}</Table.Th>
                  <Table.Th>{t('configuration.scope', 'Scope')}</Table.Th>
                  <Table.Th>{t('configuration.activePublishedVersion', 'Published version')}</Table.Th>
                  <Table.Th>{t('configuration.draftVersion', 'Draft version')}</Table.Th>
                  <Table.Th>{t('configuration.effectiveDate', 'Effective date')}</Table.Th>
                  <Table.Th style={{ textAlign: 'right' }}>{t('configuration.actions', 'Actions')}</Table.Th>
                </Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {filteredSets.length > 0 ? (
                  filteredSets.map(({ set, publishedVersion, draftVersion, lastDate }) => {
                    const isType = set.deviceTypeId != null;
                    const typeObj = isType ? typeMap.get(set.deviceTypeId!) : undefined;
                    const familyObj = set.deviceFamilyId != null ? familyMap.get(set.deviceFamilyId!) : undefined;
                    const targetLabel = isType
                      ? `${t('configuration.deviceType', 'Type')}: ${typeObj?.displayName ?? set.deviceTypeId}`
                      : `${t('configuration.deviceFamily', 'Family')}: ${familyObj?.displayName ?? set.deviceFamilyId}`;

                    const canWrite = capabilities.canWriteSet(set);

                    return (
                      <Table.Tr key={set.id}>
                        {/* Set Name */}
                        <Table.Td>
                          <Link
                            to={`/configurations/sets/${set.id}`}
                            style={{ fontWeight: 600, color: 'inherit', textDecoration: 'none' }}
                          >
                            <Text fw={600} size="sm" c="brand.6" style={{ cursor: 'pointer' }}>
                              {set.displayName}
                            </Text>
                          </Link>
                        </Table.Td>

                        {/* Target */}
                        <Table.Td>
                          <Text size="sm">{targetLabel}</Text>
                          {isType && typeObj?.deviceFamilyId != null ? (
                            <Text size="xs" c="dimmed">
                              {familyMap.get(typeObj.deviceFamilyId)?.displayName ?? ''}
                            </Text>
                          ) : null}
                        </Table.Td>

                        {/* Scope */}
                        <Table.Td>
                          <Badge
                            variant="light"
                            color={set.scopeType === 'GLOBAL' ? 'blue' : 'violet'}
                            size="sm"
                          >
                            {set.scopeType}
                            {set.organizationId != null ? ` (#${set.organizationId})` : ''}
                          </Badge>
                        </Table.Td>

                        {/* Published Version */}
                        <Table.Td>
                          {publishedVersion ? (
                            <Badge color="green" variant="filled" size="sm">
                              v{publishedVersion.versionNumber}
                            </Badge>
                          ) : (
                            <Text c="dimmed" size="xs">
                              {t('configuration.noPublished', 'None')}
                            </Text>
                          )}
                        </Table.Td>

                        {/* Draft Version */}
                        <Table.Td>
                          {draftVersion ? (
                            <Badge color="yellow" variant="light" size="sm">
                              v{draftVersion.versionNumber} ({t('configuration.statusDraft', 'Draft')})
                            </Badge>
                          ) : (
                            <Text c="dimmed" size="xs">
                              {t('configuration.noDraft', 'None')}
                            </Text>
                          )}
                        </Table.Td>

                        {/* Date */}
                        <Table.Td>
                          <Text size="xs" c="dimmed">
                            {lastDate ? new Date(lastDate).toLocaleDateString() : '—'}
                          </Text>
                        </Table.Td>

                        {/* Quick Actions */}
                        <Table.Td style={{ textAlign: 'right' }}>
                          <Group gap="xs" justify="flex-end" wrap="nowrap">
                            {draftVersion ? (
                              <Tooltip label={t('configuration.openDraft', 'Open draft')}>
                                <Button
                                  size="xs"
                                  variant="light"
                                  color="yellow"
                                  leftSection={<PencilSquareIcon style={{ width: 14, height: 14 }} />}
                                  onClick={() =>
                                    navigate(`/configurations/versions/${draftVersion.id}/edit`)
                                  }
                                >
                                  {t('configuration.openDraft', 'Open Draft')}
                                </Button>
                              </Tooltip>
                            ) : canWrite ? (
                              <Tooltip label={t('configuration.createDraft', 'Create draft')}>
                                <Button
                                  size="xs"
                                  variant="subtle"
                                  color="blue"
                                  onClick={() => navigate(`/configurations/sets/${set.id}`)}
                                >
                                  {t('configuration.createDraft', 'Create Draft')}
                                </Button>
                              </Tooltip>
                            ) : null}

                            {publishedVersion ? (
                              <Tooltip label={t('configuration.viewPublished', 'View published')}>
                                <ActionIcon
                                  variant="subtle"
                                  color="green"
                                  size="sm"
                                  onClick={() =>
                                    navigate(`/configurations/versions/${publishedVersion.id}`)
                                  }
                                  aria-label={t('configuration.viewPublished', 'View published')}
                                >
                                  <EyeIcon style={{ width: 16, height: 16 }} />
                                </ActionIcon>
                              </Tooltip>
                            ) : null}

                            <Tooltip label={t('configuration.previewWorkflow', 'Preview workflow')}>
                              <ActionIcon
                                variant="subtle"
                                color="slate"
                                size="sm"
                                onClick={() => {
                                  const query = set.deviceTypeId
                                    ? `?deviceType=${set.deviceTypeId}`
                                    : '';
                                  navigate(`/configurations/preview${query}`);
                                }}
                                aria-label={t('configuration.previewWorkflow', 'Preview workflow')}
                              >
                                <ArrowTopRightOnSquareIcon style={{ width: 16, height: 16 }} />
                              </ActionIcon>
                            </Tooltip>
                          </Group>
                        </Table.Td>
                      </Table.Tr>
                    );
                  })
                ) : (
                  <Table.Tr>
                    <Table.Td colSpan={7} style={{ textAlign: 'center', padding: '2rem' }}>
                      <Text c="dimmed">
                        {search || scopeFilter !== 'ALL' || statusFilter !== 'ALL'
                          ? t('configuration.emptySets', 'No configurations found matching filters.')
                          : t('configuration.noConfigurationsYet', 'No configurations created yet.')}
                      </Text>
                    </Table.Td>
                  </Table.Tr>
                )}
              </Table.Tbody>
            </Table>
          </Table.ScrollContainer>
        ) : null}

        {/* Modal */}
        <NewConfigurationModal
          opened={modalOpened}
          onClose={() => setModalOpened(false)}
          onSuccess={() => void reload()}
          existingSets={data?.sets}
        />
      </Stack>
    </Container>
  );
}
