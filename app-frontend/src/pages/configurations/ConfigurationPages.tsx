import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useBlocker, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  Alert,
  Badge,
  Breadcrumbs,
  Button,
  Checkbox,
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
import axios from 'axios';
import type {
  ConfigurationSetRead,
  ConfigurationVersionRead,
  OverrideMode,
  ConfigurationRuleRead,
  RuleType,
  CreateRuleRequest,
  UpdateRuleRequest,
  PublicationImpactReport,
  PublicationConflict,
  PublicationAssignment,
} from '@api/model';
import { useAuth } from '../../context/useAuth';
import { deviceTypesService } from '../../services/device-types.service';
import { deviceFamiliesService } from '../../services/device-families.service';
import {
  configurationSets,
  configurationVersions,
  rulesCatalog,
  riskManagement,
  sectionDefinitions,
  publicationImpact,
  publishVersion,
  updateVersionSettings,
} from '../../services/configurations.service';
import { usersService } from '../../services/users.service';
import { useDebouncedSearch } from '../../hooks/useDebouncedSearch';
import { useRequest } from './useRequest';

function useCapabilities() {
  const { user } = useAuth();
  const load = useCallback(() => usersService.whoAmI(), []);
  const identity = useRequest(
    load,
    !!user?.hasRole('supervisor') && !user.hasRole('administrator'),
  );
  const admin = !!user?.hasRole('administrator');
  const organizationId =
    identity.data?.status === 'ACTIVE' ? identity.data.organization?.id : undefined;
  const supervisor = !!user?.hasRole('supervisor') && organizationId != null;
  return {
    admin,
    organizationId,
    identity,
    canWriteSet: (set?: ConfigurationSetRead) =>
      !!set &&
      set.scopeType !== 'SITE' &&
      (admin ||
        (supervisor && set.scopeType === 'ORGANIZATION' && set.organizationId === organizationId)),
    canWriteRule: (owner?: number | null) =>
      admin || (supervisor && owner != null && owner === organizationId),
  };
}

function errorKey(error: unknown): 'validation' | 'denied' | 'missing' | 'conflict' | 'network' {
  if (axios.isAxiosError(error)) {
    switch (error.response?.status) {
      case 400:
        return 'validation';
      case 403:
        return 'denied';
      case 404:
        return 'missing';
      case 409:
        return 'conflict';
    }
  }
  return 'network';
}

function Message({ error, retry }: { error: unknown; retry?: () => void }) {
  const { t } = useTranslation();
  if (!error) return null;
  return (
    <Alert color="red" role="alert">
      {t(`configuration.${errorKey(error)}`)}{' '}
      {retry && (
        <Button size="xs" onClick={retry}>
          {t('configuration.retry')}
        </Button>
      )}
    </Alert>
  );
}

function useUnsavedChanges(dirty: boolean) {
  const { t } = useTranslation();
  useBlocker(useCallback(() => dirty && !window.confirm(t('configuration.discard')), [dirty, t]));
  useEffect(() => {
    const handler = (e: BeforeUnloadEvent) => {
      if (dirty) e.preventDefault();
    };
    window.addEventListener('beforeunload', handler);
    return () => window.removeEventListener('beforeunload', handler);
  }, [dirty]);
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
    () => deviceTypesService.searchDeviceTypes(effectiveTypeSearch, family ? Number(family) : undefined),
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
  const {
    input: searchInput,
    handleChange: handleSearchChange,
  } = useDebouncedSearch(search, {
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
    <Container size="xl" py="xl">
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

export function VersionsPage() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const { setId } = useParams();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [source, setSource] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [name, setName] = useState('');
  const [renameConflict, setRenameConflict] = useState(false);
  const [renameReview, setRenameReview] = useState(false);
  const [showInstructions, setShowInstructions] = useState(false);
  const [instructions, setInstructions] = useState<Record<string, string>>({
    ON_HOLD: '',
    ESCALATED: '',
    IN_REPAIR: '',
    COMPLETED: '',
    SCRAPPED: '',
  });
  useUnsavedChanges(!!name.trim());
  const load = useCallback(async () => {
    const [sets, versions] = await Promise.all([
      configurationSets.listConfigurationSets(),
      configurationSets.listConfigurationVersions(Number(setId)),
    ]);
    const set = sets.data.find((item) => item.id === Number(setId));
    if (!set) throw new Error('missing');
    return { set, versions: versions.data };
  }, [setId]);
  const result = useRequest(load, !!user && !!setId);
  const writable = capabilities.canWriteSet(result.data?.set);
  async function create() {
    setSaving(true);
    const activeInstructions = Object.fromEntries(
      Object.entries(instructions).filter(([_, v]) => v.trim()),
    );
    try {
      const response = await configurationSets.createDraftVersion(
        Number(setId),
        source || Object.keys(activeInstructions).length > 0
          ? {
              ...(source ? { sourceVersionId: Number(source) } : {}),
              ...(Object.keys(activeInstructions).length > 0
                ? { statusInstructions: activeInstructions }
                : {}),
            }
          : {},
      );
      navigate(
        `/configurations/versions/${response.data.id}${params.toString() ? `?${params}` : ''}`,
      );
    } catch (e) {
      result.setError(e);
    } finally {
      setSaving(false);
    }
  }
  async function rename(set: ConfigurationSetRead) {
    if (!name.trim()) return;
    setSaving(true);
    try {
      await configurationSets.updateConfigurationSet(set.id, {
        displayName: name.trim(),
        recordVersion: set.recordVersion,
      });
      setName('');
      await result.reload();
    } catch (e) {
      result.setError(e);
      if (errorKey(e) === 'conflict') {
        setRenameConflict(true);
        setRenameReview(false);
      }
    } finally {
      setSaving(false);
    }
  }
  return (
    <Container size="md" py="xl">
      <Stack>
        <Breadcrumbs>
          <Link to={`/configurations${params.toString() ? `?${params}` : ''}`}>
            {t('configuration.title')}
          </Link>
          {result.data && <Text>{result.data.set.displayName}</Text>}
        </Breadcrumbs>
        <Group align="center">
          <Title>{result.data?.set.displayName ?? t('configuration.versions')}</Title>
          {result.data &&
            (result.data.set.deviceFamilyId != null ? (
              <Badge color="indigo">{t('configuration.familySet')}</Badge>
            ) : (
              <Badge color="teal">{t('configuration.typeSet')}</Badge>
            ))}
        </Group>
        {result.loading && <Text>{t('busy')}</Text>}
        <Message
          error={result.error}
          retry={() =>
            void result.reload().then((ok) => {
              if (ok && renameConflict) setRenameReview(true);
            })
          }
        />
        {renameConflict && renameReview && (
          <Alert color="yellow">
            <Text>
              {t('configuration.latestName')}: {result.data?.set.displayName}
            </Text>
            <Button onClick={() => setRenameConflict(false)}>
              {t('configuration.confirmOverwrite')}
            </Button>
          </Alert>
        )}
        {result.data && (
          <>
            <Text>{result.data.set.scopeType}</Text>
            {writable && (
              <Group align="end">
                <TextInput
                  label={t('configuration.rename')}
                  value={name}
                  onChange={(e) => setName(e.currentTarget.value)}
                />
                <Button
                  disabled={renameConflict || !name.trim()}
                  loading={saving}
                  onClick={() => void rename(result.data!.set)}
                >
                  {t('configuration.save')}
                </Button>
              </Group>
            )}
            {result.data.versions.length === 0 && <Text>{t('configuration.emptyVersions')}</Text>}
            {result.data.versions.length > 0 && (
              <Table.ScrollContainer minWidth={350}>
                <Table>
                  <Table.Thead>
                    <Table.Tr>
                      <Table.Th>{t('configuration.version')}</Table.Th>
                      <Table.Th>{t('configuration.status')}</Table.Th>
                    </Table.Tr>
                  </Table.Thead>
                  <Table.Tbody>
                    {result.data.versions.map((v) => (
                      <Table.Tr key={v.id}>
                        <Table.Td>
                          <Link
                            to={`/configurations/versions/${v.id}${params.toString() ? `?${params}` : ''}`}
                          >
                            #{v.versionNumber}
                          </Link>
                        </Table.Td>
                        <Table.Td>
                          <Badge>{v.status}</Badge>
                        </Table.Td>
                      </Table.Tr>
                    ))}
                  </Table.Tbody>
                </Table>
              </Table.ScrollContainer>
            )}
            {writable && (
              <Stack gap="xs">
                <Group align="end">
                  <Select
                    label={t('configuration.copy')}
                    clearable
                    value={source}
                    onChange={setSource}
                    data={result.data.versions.map((v) => ({
                      value: String(v.id),
                      label: `#${v.versionNumber} — ${v.status}`,
                    }))}
                  />
                  <Button
                    variant="subtle"
                    size="sm"
                    onClick={() => setShowInstructions((prev) => !prev)}
                  >
                    {t('configuration.statusInstructions')} {showInstructions ? '▲' : '▼'}
                  </Button>
                  <Button disabled={!!name.trim()} loading={saving} onClick={() => void create()}>
                    {t('configuration.createDraft')}
                  </Button>
                </Group>
                {showInstructions && (
                  <Stack
                    gap="xs"
                    p="xs"
                    style={{
                      border: '1px solid var(--mantine-color-gray-3)',
                      borderRadius: 'var(--mantine-radius-sm)',
                    }}
                  >
                    <Text fw={600}>{t('configuration.statusInstructions')}</Text>
                    {['ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'COMPLETED', 'SCRAPPED'].map(
                      (status) => (
                        <TextInput
                          key={status}
                          label={t('configuration.statusInstruction', { status })}
                          value={instructions[status] ?? ''}
                          onChange={(e) =>
                            setInstructions({ ...instructions, [status]: e.currentTarget.value })
                          }
                        />
                      ),
                    )}
                  </Stack>
                )}
              </Stack>
            )}
          </>
        )}
      </Stack>
    </Container>
  );
}

export function VersionPage() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const { versionId } = useParams();
  const [params, setParams] = useSearchParams();
  const load = useCallback(async () => {
    const version = (await configurationVersions.getConfigurationVersion(Number(versionId))).data;
    const sets = (await configurationSets.listConfigurationSets()).data;
    return { version, set: sets.find((s) => s.id === version.configurationSetId) };
  }, [versionId]);
  const result = useRequest(load, !!user && !!versionId);
  const query = params.toString() ? `?${params}` : '';
  const selected = result.data?.version.sections.find(
    (s) => String(s.id) === params.get('section'),
  );
  const writable =
    result.data?.version.status === 'DRAFT' && capabilities.canWriteSet(result.data.set);
  function selectSection(id: number) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      next.set('section', String(id));
      return next;
    });
  }
  return (
    <Container size="xl" py="xl">
      <Stack>
        <Breadcrumbs>
          <Link to={`/configurations${query}`}>{t('configuration.title')}</Link>
          {result.data?.set && (
            <Link to={`/configurations/sets/${result.data.set.id}${query}`}>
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
          <Link to={`/configurations/sets/${result.data.version.configurationSetId}${query}`}>
            {t('configuration.backVersions')}
          </Link>
        )}
        <Group align="center">
          <Title>
            {t('configuration.version')} {result.data?.version.versionNumber}
          </Title>
          {result.data?.set &&
            (result.data.set.deviceFamilyId != null ? (
              <Badge color="indigo">{t('configuration.familySet')}</Badge>
            ) : (
              <Badge color="teal">{t('configuration.typeSet')}</Badge>
            ))}
        </Group>
        {result.loading && <Text>{t('busy')}</Text>}
        <Message error={result.error} retry={() => void result.reload()} />
        {result.data && (
          <>
            <Group>
              <Badge>{result.data.version.status}</Badge>
              <Text>{t('configuration.readOnly')}</Text>
              {writable && (
                <Button component={Link} to={`/configurations/versions/${versionId}/edit${query}`}>
                  {t('configuration.editable')}
                </Button>
              )}
            </Group>
            {writable && (
              <PublicationReview
                key={result.data.version.id}
                setId={result.data.version.configurationSetId}
                versionId={result.data.version.id}
                onPublished={() => void result.reload()}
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
            {result.data.set && (
              <VersionSettingsCard
                version={result.data.version}
                set={result.data.set}
                writable={writable}
                onUpdated={() => void result.reload()}
              />
            )}
            {result.data.version.sections.length === 0 ? (
              <Text>{t('configuration.emptySections')}</Text>
            ) : (
              <Grid>
                <Grid.Col span={{ base: 12, md: 4 }}>
                  <Stack>
                    <Title order={2}>{t('configuration.sections')}</Title>
                    {[...result.data.version.sections]
                      .sort((a, b) => a.sortOrder - b.sortOrder)
                      .map((section) => (
                        <Button
                          key={section.id}
                          variant={selected?.id === section.id ? 'filled' : 'light'}
                          aria-pressed={selected?.id === section.id}
                          onClick={() => selectSection(section.id)}
                        >
                          {section.sortOrder}. {section.sectionDefinitionKey}
                        </Button>
                      ))}
                  </Stack>
                </Grid.Col>
                <Grid.Col span={{ base: 12, md: 8 }}>
                  <Stack>
                    {!selected ? (
                      <Text>{t('configuration.selectSection')}</Text>
                    ) : (
                      <>
                        <Title order={2}>{selected.sectionDefinitionKey}</Title>
                        <Text>
                          {t('configuration.order')}: {selected.sortOrder}
                        </Text>
                        <Text>
                          {t('configuration.required')}:{' '}
                          {t(selected.required ? 'configuration.yes' : 'configuration.no')}
                        </Text>
                        <Text>
                          {t('configuration.mode')}: {selected.overrideMode}
                        </Text>
                        {(selected.scoreLowerCutoff != null ||
                          selected.scoreUpperCutoff != null) && (
                          <Text>
                            {t('configuration.scoreCutoffs')}: {selected.scoreLowerCutoff ?? '—'} –{' '}
                            {selected.scoreUpperCutoff ?? '—'}
                          </Text>
                        )}
                        {selected.scrapOnAllScoredRulesFail != null && (
                          <Text>
                            {t('configuration.scrapOnAllScoredRulesFail')}:{' '}
                            {t(
                              selected.scrapOnAllScoredRulesFail
                                ? 'configuration.yes'
                                : 'configuration.no',
                            )}
                          </Text>
                        )}
                        <Title order={3}>{t('configuration.rules')}</Title>
                        {selected.rules.length === 0 && (
                          <Text>{t('configuration.emptyRules')}</Text>
                        )}
                        {selected.rules.map(({ rule: item, scoreWeight }) => (
                          <Stack key={item.id} gap={0}>
                            <Text fw={600}>
                              {item.displayName} ({item.ruleKey})
                            </Text>
                            <Text>
                              {item.ruleType}
                              {scoreWeight != null
                                ? ` — ${t('configuration.ruleWeight', { weight: scoreWeight })}`
                                : ''}
                            </Text>
                            {item.description && <Text>{item.description}</Text>}
                            {item.scrapOnFailure && (
                              <Text>
                                {t('configuration.scrapOnFailure')}: {t('configuration.yes')}
                              </Text>
                            )}
                            {item.handlingInstructions && (
                              <Text>
                                {t('configuration.handlingInstructions')}:{' '}
                                {item.handlingInstructions}
                              </Text>
                            )}
                            {item.hazardousAnswer && (
                              <Text>
                                {t('configuration.hazardousAnswer')}: {item.hazardousAnswer}
                              </Text>
                            )}
                            {item.safetyPriority && (
                              <Text>
                                {t('configuration.safetyPriority')}: {item.safetyPriority}
                              </Text>
                            )}
                            {item.photoRequired && (
                              <Text>
                                {t('configuration.photoRequired')}: {t('configuration.yes')}
                              </Text>
                            )}
                            {item.fixable && (
                              <Text>
                                {t('configuration.fixable')}: {t('configuration.yes')}
                                {item.correctiveAction ? ` (${item.correctiveAction})` : ''}
                              </Text>
                            )}
                          </Stack>
                        ))}
                      </>
                    )}
                  </Stack>
                </Grid.Col>
              </Grid>
            )}
          </>
        )}
      </Stack>
    </Container>
  );
}

function PublicationReview({
  setId,
  versionId,
  onPublished,
}: {
  setId: number;
  versionId: number;
  onPublished: () => void;
}) {
  const { t } = useTranslation();
  const [report, setReport] = useState<PublicationImpactReport>();
  const [error, setError] = useState<unknown>();
  const [notice, setNotice] = useState<'' | 'stale' | 'ambiguous' | 'confirmationRequired'>('');
  const [conflicts, setConflicts] = useState<PublicationConflict[]>([]);
  const [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false);
  const hasGaps = !!report && report.newlyUnavailable.length > 0;
  async function review(stale = false) {
    setBusy(true);
    setReport(undefined);
    setConfirmed(false);
    setError(undefined);
    setConflicts([]);
    setNotice(stale ? 'stale' : '');
    try {
      setReport(await publicationImpact(versionId));
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }
  async function publish() {
    if (!report || report.conflicts.length || conflicts.length || (hasGaps && !confirmed)) return;
    setBusy(true);
    setError(undefined);
    setNotice('');
    try {
      await publishVersion(setId, versionId, {
        candidateRevision: report.candidateRevision,
        fingerprint: report.fingerprint,
        confirmGaps: confirmed,
      });
      setReport(undefined);
      onPublished();
    } catch (e) {
      const body =
        axios.isAxiosError(e) && e.response?.status === 409 ? e.response.data : undefined;
      if (body?.code === 'STALE_REPORT') {
        await review(true);
        return;
      }
      if (body?.code === 'AMBIGUOUS_ASSIGNMENTS') {
        setConflicts(body.conflicts ?? []);
        setNotice('ambiguous');
        setReport(undefined);
      } else if (body?.code === 'GAP_CONFIRMATION_REQUIRED') {
        setConfirmed(false);
        setNotice('confirmationRequired');
      } else setError(e);
    } finally {
      setBusy(false);
    }
  }
  const assignment = (value: PublicationAssignment) =>
    value.conflictingSetIds.length
      ? t('publication.sets', { ids: value.conflictingSetIds.join(', ') })
      : value.setId == null
        ? t('publication.none')
        : t('publication.assignment', { set: value.setId, version: value.versionId });
  const conflictList = (items: PublicationConflict[]) =>
    items.map((item) => (
      <Text
        key={`${item.layer}-${item.typeId}-${item.organizationId ?? 'none'}-${item.setIds.join(',')}`}
      >
        {t('publication.context', {
          type: item.typeId,
          layer: t(`publication.${item.layer}`),
          organization: item.organizationId ?? '—',
        })}{' '}
        — {t('publication.sets', { ids: item.setIds.join(', ') })}
      </Text>
    ));
  return (
    <Stack>
      <Button onClick={() => void review()} loading={busy} disabled={busy}>
        {t('publication.review')}
      </Button>
      {notice && (
        <Alert color="yellow" role="alert">
          {t(`publication.${notice}`)}
        </Alert>
      )}
      <Message error={error} retry={() => void review()} />
      {conflicts.length > 0 && <Alert color="red">{conflictList(conflicts)}</Alert>}
      {report && (
        <Stack>
          <Title order={2}>{t('publication.title')}</Title>
          <Text>{t('publication.scopeNote')}</Text>
          <Title order={3}>{t('publication.changes')}</Title>
          {report.changes.length === 0 && <Text>{t('publication.noChanges')}</Text>}
          {report.changes.map((change) => (
            <Text key={`${change.layer}-${change.typeId}-${change.organizationId ?? 'none'}`}>
              {t('publication.context', {
                type: change.typeId,
                layer: t(`publication.${change.layer}`),
                organization: change.organizationId ?? '—',
              })}
              : {assignment(change.before)} → {assignment(change.after)}{' '}
              {change.lost && t('publication.lost')}
            </Text>
          ))}
          <Title order={3}>{t('publication.availability')}</Title>
          {report.availability.map((item) => (
            <Text key={`${item.organizationId}-${item.typeId}`}>
              {t('publication.unavailableContext', {
                type: item.typeId,
                organization: item.organizationId,
              })}
              : {t(item.available ? 'publication.available' : 'publication.notAvailable')}
            </Text>
          ))}
          <Title order={3}>{t('publication.unavailable')}</Title>
          {report.newlyUnavailable.length === 0 ? (
            <Text>{t('publication.noUnavailable')}</Text>
          ) : (
            report.newlyUnavailable.map((context) => (
              <Text key={`${context.organizationId ?? 'none'}-${context.typeId}`}>
                {t('publication.unavailableContext', {
                  type: context.typeId,
                  organization: context.organizationId,
                })}
              </Text>
            ))
          )}
          {report.conflicts.length > 0 && (
            <Alert color="red">
              <Text>{t('publication.ambiguous')}</Text>
              {conflictList(report.conflicts)}
            </Alert>
          )}
          {hasGaps && (
            <Checkbox
              label={t('publication.confirmGaps')}
              checked={confirmed}
              onChange={(e) => setConfirmed(e.currentTarget.checked)}
            />
          )}
          <Button
            disabled={busy || report.conflicts.length > 0 || (hasGaps && !confirmed)}
            loading={busy}
            onClick={() => void publish()}
          >
            {t('publication.publish')}
          </Button>
        </Stack>
      )}
    </Stack>
  );
}

function ruleTypeForPhase(phaseType: string | undefined): RuleType | undefined {
  switch (phaseType) {
    case 'SAFETY_CHECK':
      return 'SAFETY_GATE';
    case 'INSPECTION':
      return 'INSPECTION_POINT';
    case 'ACTION':
      return 'APPROVED_ACTION';
    default:
      return undefined;
  }
}

function VersionSettingsCard({
  version,
  set,
  writable,
  onUpdated,
}: {
  version: ConfigurationVersionRead;
  set: ConfigurationSetRead;
  writable: boolean;
  onUpdated: () => Promise<void> | void;
}) {
  const { t } = useTranslation();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>();
  const isFamily = set.deviceFamilyId != null;

  async function updateSetting(val: boolean) {
    setBusy(true);
    setError(undefined);
    try {
      await updateVersionSettings(version.id, {
        recordVersion: version.recordVersion,
        ...(isFamily ? { familyOnlyStart: val } : { typeUsesFamily: val }),
      });
      await onUpdated();
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Stack
      gap="xs"
      p="sm"
      style={{
        border: '1px solid var(--mantine-color-gray-3)',
        borderRadius: 'var(--mantine-radius-md)',
      }}
    >
      <Title order={3}>{t('configuration.versionSettings')}</Title>
      {isFamily ? (
        writable ? (
          <Checkbox
            label={t('configuration.familyOnlyStart')}
            description={t('configuration.familyOnlyStartDesc')}
            checked={version.familyOnlyStart !== false}
            disabled={busy}
            onChange={(e) => void updateSetting(e.currentTarget.checked)}
          />
        ) : (
          <Text>
            <Text span fw={600}>
              {t('configuration.familyOnlyStart')}:
            </Text>{' '}
            {t(version.familyOnlyStart !== false ? 'configuration.yes' : 'configuration.no')}
          </Text>
        )
      ) : writable ? (
        <Checkbox
          label={t('configuration.typeUsesFamily')}
          description={t('configuration.typeUsesFamilyDesc')}
          checked={version.typeUsesFamily !== false}
          disabled={busy}
          onChange={(e) => void updateSetting(e.currentTarget.checked)}
        />
      ) : (
        <Text>
          <Text span fw={600}>
            {t('configuration.typeUsesFamily')}:
          </Text>{' '}
          {t(version.typeUsesFamily !== false ? 'configuration.yes' : 'configuration.no')}
        </Text>
      )}
      <Message error={error} retry={() => void onUpdated()} />
    </Stack>
  );
}

export function DraftEditor() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const { versionId } = useParams();
  const [params] = useSearchParams();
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
  const [description, setDescription] = useState('');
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
  const [selectedRule, setSelectedRule] = useState<string | null>(null);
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
    setSelectedRule(null);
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
    setDescription(selected === 'new' ? '' : (selected.description ?? ''));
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
      description,
      global: rule === 'new' ? !family && result.data?.set?.deviceFamilyId == null : rule.global,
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
        ...(fixable && correctiveAction.trim() ? { correctiveAction: correctiveAction.trim() } : {}),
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
  return (
    <Container size="md" py="xl">
      <Stack>
        {result.data && (
          <Link
            to={`/configurations/sets/${result.data.version.configurationSetId}${params.toString() ? `?${params}` : ''}`}
          >
            {t('configuration.backVersions')}
          </Link>
        )}
        <Group align="center">
          <Title>
            {t('configuration.version')} {result.data?.version.versionNumber}
          </Title>
          {result.data?.set &&
            (result.data.set.deviceFamilyId != null ? (
              <Badge color="indigo">{t('configuration.familySet')}</Badge>
            ) : (
              <Badge color="teal">{t('configuration.typeSet')}</Badge>
            ))}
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
            {result.data.set && (
              <VersionSettingsCard
                version={result.data.version}
                set={result.data.set}
                writable={writable}
                onUpdated={() => void result.reload()}
              />
            )}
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
                        {editing === section.id && !rule && (
                          <Stack>
                            <TextInput
                              type="number"
                              label={t('configuration.order')}
                              value={order}
                              onChange={(e) => {
                                setOrder(e.currentTarget.value);
                                setDirty(true);
                              }}
                            />
                            <Checkbox
                              label={t('configuration.required')}
                              checked={required}
                              onChange={(e) => {
                                setRequired(e.currentTarget.checked);
                                setDirty(true);
                              }}
                            />
                            {isFamilySet ? (
                              <Text size="sm" c="dimmed">
                                {t('configuration.baseSection')}
                              </Text>
                            ) : (
                              <Select
                                label={t('configuration.mode')}
                                value={mode}
                                data={['REPLACE', 'MERGE']}
                                onChange={(v) => {
                                  if (v) {
                                    setMode(v as OverrideMode);
                                    setDirty(true);
                                  }
                                }}
                              />
                            )}
                            <Group grow>
                              <TextInput
                                type="number"
                                min={0}
                                max={10}
                                step={0.1}
                                label={t('configuration.scoreLowerCutoff')}
                                value={lowerCutoff}
                                disabled={resetCutoffs}
                                onChange={(e) => {
                                  setLowerCutoff(e.currentTarget.value);
                                  setDirty(true);
                                }}
                              />
                              <TextInput
                                type="number"
                                min={0}
                                max={10}
                                step={0.1}
                                label={t('configuration.scoreUpperCutoff')}
                                value={upperCutoff}
                                disabled={resetCutoffs}
                                onChange={(e) => {
                                  setUpperCutoff(e.currentTarget.value);
                                  setDirty(true);
                                }}
                              />
                            </Group>
                            <Checkbox
                              label={t('configuration.resetScoreCutoffs')}
                              checked={resetCutoffs}
                              onChange={(e) => {
                                setResetCutoffs(e.currentTarget.checked);
                                if (e.currentTarget.checked) {
                                  setLowerCutoff('');
                                  setUpperCutoff('');
                                }
                                setDirty(true);
                              }}
                            />
                            <Checkbox
                              label={t('configuration.scrapOnAllScoredRulesFail')}
                              checked={scrapOnAllScoredRulesFail}
                              onChange={(e) => {
                                setScrapOnAllScoredRulesFail(e.currentTarget.checked);
                                setDirty(true);
                              }}
                            />
                            {ruleIds.map((id, index) => (
                              <Group key={id}>
                                <Text>
                                  {section.rules.find((r) => r.rule.id === id)?.rule.displayName ??
                                    catalog.data?.find((r) => r.id === id)?.displayName ??
                                    id}
                                </Text>
                                <TextInput
                                  style={{ width: 120 }}
                                  type="number"
                                  min={0}
                                  max={10}
                                  step={0.1}
                                  placeholder={t('configuration.scoreWeight')}
                                  value={ruleWeights[id] ?? ''}
                                  onChange={(e) => {
                                    setRuleWeights({ ...ruleWeights, [id]: e.currentTarget.value });
                                    setDirty(true);
                                  }}
                                />
                                <Button
                                  size="xs"
                                  disabled={index === 0}
                                  onClick={() => move(index, -1)}
                                >
                                  {t('configuration.up')}
                                </Button>
                                <Button
                                  size="xs"
                                  disabled={index === ruleIds.length - 1}
                                  onClick={() => move(index, 1)}
                                >
                                  {t('configuration.down')}
                                </Button>
                                <Button
                                  size="xs"
                                  onClick={() => {
                                    setRuleIds(ruleIds.filter((item) => item !== id));
                                    setDirty(true);
                                  }}
                                >
                                  {t('configuration.removeRule')}
                                </Button>
                              </Group>
                            ))}
                            <Group align="end">
                              <Select
                                label={t('configuration.existingRule')}
                                value={selectedRule}
                                onChange={setSelectedRule}
                                data={(catalog.data ?? [])
                                  .filter(
                                    (item) =>
                                      (item.global ||
                                        (effectiveFamilyId != null &&
                                          item.deviceFamilyId === effectiveFamilyId)) &&
                                      (item.organizationId == null ||
                                        (result.data!.set?.scopeType === 'ORGANIZATION' &&
                                          item.organizationId ===
                                            result.data!.set.organizationId)) &&
                                      item.ruleType ===
                                        ruleTypeForPhase(
                                          definitions.data?.find(
                                            (d) => d.key === section.sectionDefinitionKey,
                                          )?.phaseType,
                                        ) &&
                                      !ruleIds.includes(item.id),
                                  )
                                  .map((item) => ({
                                    value: String(item.id),
                                    label: `${item.displayName} (${item.ruleKey})`,
                                  }))}
                              />
                              <Button
                                disabled={!selectedRule}
                                onClick={() => {
                                  if (selectedRule && !ruleIds.includes(Number(selectedRule))) {
                                    setRuleIds([...ruleIds, Number(selectedRule)]);
                                    setDirty(true);
                                  }
                                  setSelectedRule(null);
                                }}
                              >
                                {t('configuration.linkRule')}
                              </Button>
                            </Group>
                            <Message error={catalog.error} retry={() => void catalog.reload()} />
                            <Message
                              error={isFamilySet ? familyInfo.error : device.error}
                              retry={() =>
                                void (isFamilySet ? familyInfo.reload() : device.reload())
                              }
                            />
                            <Button
                              disabled={
                                conflicted ||
                                !dirty ||
                                !order.trim() ||
                                !Number.isInteger(Number(order))
                              }
                              loading={saving}
                              onClick={() => void save()}
                            >
                              {t('configuration.save')}
                            </Button>
                          </Stack>
                        )}
                        {editing === section.id && (
                          <>
                            <Button size="xs" onClick={() => chooseRule('new')}>
                              {t('configuration.addRule')}
                            </Button>
                            {rule && (
                              <Stack>
                                {createdRuleId && (
                                  <Alert color="yellow">
                                    {t('configuration.linkPending', { id: createdRuleId })}
                                  </Alert>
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
                                  disabled={!!createdRuleId}
                                  value={description}
                                  onChange={(e) => {
                                    setDescription(e.currentTarget.value);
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
                                      data={
                                        riskCharacteristics.data?.map((rc) => ({
                                          value: String(rc.id),
                                          label: `${rc.characteristic} (${rc.code})`,
                                        })) ?? []
                                      }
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
                                  onClick={() => void saveRule()}
                                >
                                  {createdRuleId
                                    ? t('configuration.retryLink')
                                    : t('configuration.saveRule')}
                                </Button>
                              </Stack>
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
          </>
        )}
      </Stack>
    </Container>
  );
}
