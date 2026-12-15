import { useCallback, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  Alert,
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
import { useTranslation } from 'react-i18next';
import { useAuth } from '../../context/useAuth';
import { deviceTypesService } from '../../services/device-types.service';
import { deviceFamiliesService } from '../../services/device-families.service';
import { configurationSets } from '../../services/configurations.service';
import { useDebouncedSearch } from '../../hooks/useDebouncedSearch';
import { useRequest } from './useRequest';
import { Message, useCapabilities, useUnsavedChanges } from './configurationShared';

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
  const [name, setName] = useState('');
  const [scope, setScope] = useState('GLOBAL');
  const [organization, setOrganization] = useState('');
  const [saving, setSaving] = useState(false);
  useUnsavedChanges(!!name.trim());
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
  const orgId = capabilities.admin ? Number(organization) : capabilities.organizationId;
  const organizationScope = !capabilities.admin || scope === 'ORGANIZATION';
  const familySetExists =
    view === 'families' &&
    Boolean(selectedFamily) &&
    ((organizationScope &&
      Boolean(orgId) &&
      filtered?.some((s) => s.scopeType === 'ORGANIZATION' && s.organizationId === orgId)) ||
      (!organizationScope && filtered?.some((s) => s.scopeType === 'GLOBAL')));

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
      await sets.reload();
    } catch (e) {
      sets.setError(e);
    } finally {
      setSaving(false);
    }
  }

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
                      </Table.Tr>
                    </Table.Thead>
                    <Table.Tbody>
                      {types.data
                        ?.filter((d) => d.id != null)
                        .map((d) => (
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
                          </Table.Tr>
                        ))}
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
                      </Table.Tr>
                    </Table.Thead>
                    <Table.Tbody>
                      {filteredFamilies.map((f) => (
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
                        </Table.Tr>
                      ))}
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
              {familySetExists && (
                <Alert color="yellow">{t('configuration.familySetExists')}</Alert>
              )}
              {(capabilities.admin || capabilities.organizationId != null) && (
                <Group align="end">
                  {capabilities.admin && (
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
                      capabilities.admin && scope === 'GLOBAL'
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
                      (capabilities.admin &&
                        scope === 'ORGANIZATION' &&
                        (!Number.isInteger(Number(organization)) || Number(organization) <= 0))
                    }
                    loading={saving}
                    onClick={() => void create()}
                  >
                    {t('configuration.create')}
                  </Button>
                </Group>
              )}
            </Stack>
          </Grid.Col>
        </Grid>
        <Message
          error={capabilities.identity.error}
          retry={() => void capabilities.identity.reload()}
        />
      </Stack>
    </Container>
  );
}
