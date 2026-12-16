import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  Alert,
  Badge,
  Button,
  Container,
  Grid,
  Group,
  SegmentedControl,
  Select,
  Stack,
  Table,
  Text,
  TextInput,
  Title,
} from '@mantine/core';
import { PlusIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { ConfigurationSetRead } from '@api/model';
import { useAuth } from '../../context/useAuth';
import { deviceTypesService } from '../../services/device-types.service';
import { deviceFamiliesService } from '../../services/device-families.service';
import { configurationSets } from '../../services/configurations.service';
import { useDebouncedSearch } from '../../hooks/useDebouncedSearch';
import { useRequest } from './useRequest';
import { Message, useCapabilities, useUnsavedChanges } from './configurationShared';
import { NewConfigurationModal } from './NewConfigurationModal';

interface CreateSetFormProps {
  view: 'types' | 'families';
  selected: string;
  selectedFamily: string;
  filteredSets?: ConfigurationSetRead[];
  admin: boolean;
  userOrganizationId?: number;
  onCreated: () => Promise<unknown> | void;
}

function CreateSetForm({
  view,
  selected,
  selectedFamily,
  filteredSets,
  admin,
  userOrganizationId,
  onCreated,
}: CreateSetFormProps) {
  const { t } = useTranslation();
  const [name, setName] = useState('');
  const [scope, setScope] = useState('GLOBAL');
  const [organization, setOrganization] = useState('');
  const [saving, setSaving] = useState(false);
  useUnsavedChanges(!!name.trim());

  const orgId = admin ? Number(organization) : userOrganizationId;
  const organizationScope = !admin || scope === 'ORGANIZATION';
  const familySetExists =
    view === 'families' &&
    Boolean(selectedFamily) &&
    ((organizationScope &&
      Boolean(orgId) &&
      filteredSets?.some((s) => s.scopeType === 'ORGANIZATION' && s.organizationId === orgId)) ||
      (!organizationScope && filteredSets?.some((s) => s.scopeType === 'GLOBAL')));

  async function create() {
    if (organizationScope && (!orgId || !Number.isInteger(orgId) || orgId <= 0)) return;
    if (!name.trim()) return;
    if (view === 'families') {
      if (!selectedFamily || familySetExists) return;
    } else {
      if (!selected) return;
    }
    setSaving(true);
    try {
      if (view === 'families') {
        await configurationSets.createConfigurationSet({
          deviceFamilyId: Number(selectedFamily),
          scopeType: organizationScope ? 'ORGANIZATION' : 'GLOBAL',
          ...(organizationScope ? { organizationId: orgId } : {}),
          displayName: name.trim(),
        });
      } else {
        await configurationSets.createConfigurationSet({
          deviceTypeId: Number(selected),
          scopeType: organizationScope ? 'ORGANIZATION' : 'GLOBAL',
          ...(organizationScope ? { organizationId: orgId } : {}),
          displayName: name.trim(),
        });
      }
      setName('');
      await onCreated();
    } finally {
      setSaving(false);
    }
  }

  if (!admin && userOrganizationId == null) {
    return null;
  }

  return (
    <>
      {familySetExists && <Alert color="yellow">{t('configuration.familySetExists')}</Alert>}
      <Group align="end">
        {admin && (
          <>
            <Select
              label={t('configuration.scope')}
              value={scope}
              onChange={(v) => setScope(v ?? 'GLOBAL')}
              data={['GLOBAL', 'ORGANIZATION']}
            />
            {scope === 'ORGANIZATION' && (
              <TextInput
                type="number"
                label={t('configuration.organization')}
                value={organization}
                onChange={(e) => setOrganization(e.currentTarget.value)}
              />
            )}
          </>
        )}
        <TextInput
          label={t(
            admin && scope === 'GLOBAL'
              ? 'configuration.newGlobal'
              : 'configuration.newOrganization',
          )}
          value={name}
          onChange={(e) => setName(e.currentTarget.value)}
        />
        <Button
          disabled={
            (view === 'types' ? !selected : !selectedFamily || familySetExists) ||
            !name.trim() ||
            (admin &&
              scope === 'ORGANIZATION' &&
              (!Number.isInteger(Number(organization)) || Number(organization) <= 0))
          }
          loading={saving}
          onClick={() => void create()}
        >
          {t('configuration.create')}
        </Button>
      </Group>
    </>
  );
}

export function SetsPage() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const view = params.get('view') === 'families' ? 'families' : 'types';
  const search = params.get('search') ?? '';
  const family = params.get('family') ?? '';
  const selected = params.get('deviceType') ?? '';
  const selectedFamily = params.get('deviceFamily') ?? '';
  const authenticated = !!user;
  const [modalOpened, setModalOpened] = useState(false);
  const [versionStatusMap, setVersionStatusMap] = useState<
    Map<number, { hasPublished: boolean; hasDraft: boolean }>
  >(() => new Map());
  const loadSets = useCallback(
    async () => (await configurationSets.listConfigurationSets()).data,
    [],
  );
  const loadFamilies = useCallback(() => deviceFamiliesService.searchDeviceFamilies(), []);
  const effectiveTypeSearch = search.trim().length >= 2 ? search.trim() : '';
  const loadTypes = useCallback(
    () =>
      deviceTypesService.searchDeviceTypes(
        effectiveTypeSearch,
        family ? Number(family) : undefined,
      ),
    [effectiveTypeSearch, family],
  );
  const sets = useRequest(loadSets, !!user);
  const families = useRequest(loadFamilies, !!user);
  const types = useRequest(loadTypes, authenticated);

  useEffect(() => {
    if (!sets.data || typeof configurationSets.listConfigurationVersions !== 'function') return;
    let active = true;

    void Promise.all(
      sets.data.map(async (s) => {
        try {
          const res = await configurationSets.listConfigurationVersions(s.id);
          const versions = res?.data ?? [];
          return {
            setId: s.id,
            hasPublished: versions.some((v) => v.status === 'PUBLISHED'),
            hasDraft: versions.some((v) => v.status === 'DRAFT'),
          };
        } catch {
          return { setId: s.id, hasPublished: false, hasDraft: false };
        }
      }),
    ).then((entries) => {
      if (!active) return;
      setVersionStatusMap(
        new Map(entries.map((e) => [e.setId, { hasPublished: e.hasPublished, hasDraft: e.hasDraft }])),
      );
    });

    return () => {
      active = false;
    };
  }, [sets.data]);
  const filtered = sets.data?.filter((s) =>
    view === 'families'
      ? selectedFamily && s.deviceFamilyId === Number(selectedFamily)
      : selected && s.deviceTypeId === Number(selected),
  );
  function updateParam(key: string, value: string | null) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (value) next.set(key, value);
      else next.delete(key);
      return next;
    });
  }
  const { input: searchInput, handleChange: handleSearchChange } = useDebouncedSearch(search, {
    delay: 250,
    minChars: 2,
    onSearchChange: (value) => updateParam('search', value),
  });

  const familySearch = (search.trim().length >= 2 ? search.trim() : '').toLowerCase();
  const filteredFamilies = (families.data ?? [])
    .filter((f) => f.id != null)
    .filter(
      (f) =>
        !familySearch ||
        f.displayName?.toLowerCase().includes(familySearch) ||
        f.categoryEu6?.toLowerCase().includes(familySearch) ||
        f.categoryEu10?.toLowerCase().includes(familySearch),
    );
  const familyNames = useMemo(
    () => new Map((families.data ?? []).map((f) => [f.id, f.displayName])),
    [families.data],
  );

  return (
    <Container size="xl" ml={0} py="xl">
      <Stack>
        <Group justify="space-between" align="center">
          <Title>{t('configuration.title')}</Title>
          <Group gap="sm">
            {capabilities.admin || capabilities.organizationId != null ? (
              <Button
                leftSection={<PlusIcon style={{ width: 16, height: 16 }} />}
                size="sm"
                onClick={() => setModalOpened(true)}
              >
                {t('configuration.newConfiguration', 'New configuration')}
              </Button>
            ) : null}
            <SegmentedControl
              value={view}
              onChange={(val) => {
                updateParam('view', val === 'families' ? 'families' : null);
                if (val === 'families') {
                  updateParam('deviceType', null);
                } else {
                  updateParam('deviceFamily', null);
                }
              }}
              data={[
                { label: t('configuration.deviceTypes', 'Device types'), value: 'types' },
                { label: t('configuration.deviceFamilies', 'Device families'), value: 'families' },
              ]}
            />
          </Group>
        </Group>
        {view === 'types' ? (
          <Group grow align="end">
            <TextInput
              label={t('configuration.search')}
              value={searchInput}
              onChange={(e) => handleSearchChange(e.currentTarget.value)}
            />
            <Select
              label={t('configuration.deviceFamily')}
              clearable
              value={family || null}
              onChange={(value) => updateParam('family', value)}
              data={(families.data ?? [])
                .filter((f) => f.id != null)
                .map((f) => ({ value: String(f.id), label: f.displayName || String(f.id) }))}
            />
          </Group>
        ) : (
          <TextInput
            label={t('configuration.searchFamilies')}
            value={searchInput}
            onChange={(e) => handleSearchChange(e.currentTarget.value)}
          />
        )}
        <Message error={types.error} retry={() => void types.reload()} />
        <Message error={families.error} retry={() => void families.reload()} />
        <Message error={sets.error} retry={() => void sets.reload()} />
        {(sets.loading || (view === 'types' ? types.loading : false) || families.loading) && (
          <Text>{t('busy')}</Text>
        )}
        <Grid>
          <Grid.Col span={{ base: 12, md: 7 }}>
            {view === 'types' ? (
              <>
                <Table.ScrollContainer minWidth={400}>
                  <Table>
                    <Table.Thead>
                      <Table.Tr>
                        <Table.Th>{t('configuration.deviceType')}</Table.Th>
                        <Table.Th>{t('configuration.deviceFamily')}</Table.Th>
                        <Table.Th>{t('configuration.status', 'Status')}</Table.Th>
                      </Table.Tr>
                    </Table.Thead>
                    <Table.Tbody>
                      {types.data
                        ?.filter((d) => d.id != null)
                        .map((d) => {
                          const matchingSets = sets.data?.filter((s) => s.deviceTypeId === d.id) ?? [];
                          const familyMatchingSets =
                            d.deviceFamilyId != null
                              ? sets.data?.filter((s) => s.deviceFamilyId === d.deviceFamilyId) ?? []
                              : [];
                          let statusBadge = (
                            <Badge color="gray" variant="outline" size="sm">
                              {t('configuration.statusUnconfigured', 'Unconfigured')}
                            </Badge>
                          );
                          if (matchingSets.length > 0) {
                            const hasPublished = matchingSets.some(
                              (s) => versionStatusMap.get(s.id)?.hasPublished,
                            );
                            const hasDraft = matchingSets.some(
                              (s) => versionStatusMap.get(s.id)?.hasDraft,
                            );
                            if (hasPublished) {
                              statusBadge = (
                                <Badge color="green" variant="filled" size="sm">
                                  {t('configuration.statusPublished', 'Published')}
                                </Badge>
                              );
                            } else if (hasDraft) {
                              statusBadge = (
                                <Badge color="yellow" variant="light" size="sm">
                                  {t('configuration.statusDraft', 'Draft')}
                                </Badge>
                              );
                            } else {
                              statusBadge = (
                                <Badge color="blue" variant="light" size="sm">
                                  {t('configuration.statusConfigured', 'Configured')}
                                </Badge>
                              );
                            }
                          } else if (familyMatchingSets.length > 0) {
                            const hasPublished = familyMatchingSets.some(
                              (s) => versionStatusMap.get(s.id)?.hasPublished,
                            );
                            statusBadge = (
                              <Badge color="teal" variant="light" size="sm">
                                {hasPublished
                                  ? t('configuration.statusFamilyPublished', 'Published (Family)')
                                  : t('configuration.statusFamilyCovered', 'Covered by family')}
                              </Badge>
                            );
                          }

                          return (
                            <Table.Tr key={d.id} aria-selected={String(d.id) === selected}>
                              <Table.Td>
                                <Button
                                  variant="subtle"
                                  onClick={() => updateParam('deviceType', String(d.id))}
                                >
                                  {d.displayName || d.id}
                                </Button>
                              </Table.Td>
                              <Table.Td>
                                {(d.deviceFamilyId != null
                                  ? familyNames.get(d.deviceFamilyId)
                                  : undefined) ?? '—'}
                              </Table.Td>
                              <Table.Td>{statusBadge}</Table.Td>
                            </Table.Tr>
                          );
                        })}
                    </Table.Tbody>
                  </Table>
                </Table.ScrollContainer>
                {!types.loading && types.data?.length === 0 && (
                  <Text>{t('configuration.emptyDevices')}</Text>
                )}
              </>
            ) : (
              <>
                <Table.ScrollContainer minWidth={400}>
                  <Table>
                    <Table.Thead>
                      <Table.Tr>
                        <Table.Th>{t('configuration.deviceFamily')}</Table.Th>
                        <Table.Th>{t('configuration.categoryEu6', 'EU6 Category')}</Table.Th>
                        <Table.Th>{t('configuration.status', 'Status')}</Table.Th>
                      </Table.Tr>
                    </Table.Thead>
                    <Table.Tbody>
                      {filteredFamilies.map((f) => {
                        const matchingSets = sets.data?.filter((s) => s.deviceFamilyId === f.id) ?? [];
                        let familyBadge = (
                          <Badge color="gray" variant="outline" size="sm">
                            {t('configuration.statusUnconfigured', 'Unconfigured')}
                          </Badge>
                        );
                        if (matchingSets.length > 0) {
                          const hasPublished = matchingSets.some(
                            (s) => versionStatusMap.get(s.id)?.hasPublished,
                          );
                          const hasDraft = matchingSets.some(
                            (s) => versionStatusMap.get(s.id)?.hasDraft,
                          );
                          if (hasPublished) {
                            familyBadge = (
                              <Badge color="green" variant="filled" size="sm">
                                {t('configuration.statusPublished', 'Published')}
                              </Badge>
                            );
                          } else if (hasDraft) {
                            familyBadge = (
                              <Badge color="yellow" variant="light" size="sm">
                                {t('configuration.statusDraft', 'Draft')}
                              </Badge>
                            );
                          } else {
                            familyBadge = (
                              <Badge color="blue" variant="light" size="sm">
                                {t('configuration.statusConfigured', 'Configured')}
                              </Badge>
                            );
                          }
                        }

                        return (
                          <Table.Tr key={f.id} aria-selected={String(f.id) === selectedFamily}>
                            <Table.Td>
                              <Button
                                variant="subtle"
                                onClick={() => updateParam('deviceFamily', String(f.id))}
                              >
                                {f.displayName || f.id}
                              </Button>
                            </Table.Td>
                            <Table.Td>{f.categoryEu6 ?? f.categoryEu10 ?? '—'}</Table.Td>
                            <Table.Td>{familyBadge}</Table.Td>
                          </Table.Tr>
                        );
                      })}
                    </Table.Tbody>
                  </Table>
                </Table.ScrollContainer>
                {!families.loading && filteredFamilies.length === 0 && (
                  <Text>{t('configuration.emptyFamilies')}</Text>
                )}
              </>
            )}
          </Grid.Col>
          <Grid.Col span={{ base: 12, md: 5 }}>
            <Stack>
              <Title order={2}>{t('configuration.assignedSets')}</Title>
              {view === 'types'
                ? !selected && <Text>{t('configuration.selectDevice')}</Text>
                : !selectedFamily && <Text>{t('configuration.selectFamily')}</Text>}
              {((view === 'types' && selected) || (view === 'families' && selectedFamily)) &&
                filtered?.length === 0 && <Text>{t('configuration.emptySets')}</Text>}
              {filtered?.map((set) => (
                <Link
                  key={set.id}
                  to={`/configurations/sets/${set.id}${params.toString() ? `?${params}` : ''}`}
                >
                  {set.displayName} — {set.scopeType}
                  {set.organizationId != null
                    ? ` — ${t('configuration.organization')}: ${set.organizationId}`
                    : ''}
                </Link>
              ))}
              <CreateSetForm
                view={view}
                selected={selected}
                selectedFamily={selectedFamily}
                filteredSets={filtered}
                admin={capabilities.admin}
                userOrganizationId={capabilities.organizationId}
                onCreated={() => sets.reload()}
              />
            </Stack>
          </Grid.Col>
        </Grid>
        <Message
          error={capabilities.identity.error}
          retry={() => void capabilities.identity.reload()}
        />
        <NewConfigurationModal
          opened={modalOpened}
          onClose={() => setModalOpened(false)}
          initialTargetType={view}
          initialTargetId={
            view === 'families'
              ? selectedFamily
                ? Number(selectedFamily)
                : undefined
              : selected
                ? Number(selected)
                : undefined
          }
          existingSets={sets.data}
          onSuccess={() => void sets.reload()}
        />
      </Stack>
    </Container>
  );
}
