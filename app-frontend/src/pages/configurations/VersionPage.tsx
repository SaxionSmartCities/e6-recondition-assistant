import { useCallback, useEffect, useState } from 'react';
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
  Stack,
  Text,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { toast } from 'react-toastify';
import { useAuth } from '../../context/useAuth';
import { configurationSets, configurationVersions } from '../../services/configurations.service';
import { deviceTypesService } from '../../services/device-types.service';
import { deviceFamiliesService } from '../../services/device-families.service';
import { useRequest } from './useRequest';
import { Message, useCapabilities } from './configurationShared';
import { PublicationReview } from './PublicationReview';
import { VersionSettingsCard } from './VersionSettingsCard';

export function VersionPage() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const { versionId } = useParams();
  const [params, setParams] = useSearchParams();
  const navigate = useNavigate();
  const [targetName, setTargetName] = useState<string | null>(null);
  const [creatingDraft, setCreatingDraft] = useState(false);
  const [publishModalOpened, setPublishModalOpened] = useState(false);
  const [deleteModalOpened, setDeleteModalOpened] = useState(false);
  const [deletingDraft, setDeletingDraft] = useState(false);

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

  useEffect(() => {
    const s = result.data?.set;
    if (!s) return;
    const currentSet = s;
    let active = true;
    async function loadTarget() {
      try {
        if (
          currentSet.deviceTypeId != null &&
          typeof deviceTypesService?.getDeviceType === 'function'
        ) {
          const dt = await deviceTypesService.getDeviceType(currentSet.deviceTypeId);
          if (active && dt?.displayName) setTargetName(dt.displayName);
        } else if (
          currentSet.deviceFamilyId != null &&
          typeof deviceFamiliesService?.getDeviceFamily === 'function'
        ) {
          const df = await deviceFamiliesService.getDeviceFamily(currentSet.deviceFamilyId);
          if (active && df?.displayName) setTargetName(df.displayName);
        }
      } catch {
        // Fallback to ID
      }
    }
    void loadTarget();
    return () => {
      active = false;
    };
  }, [result.data?.set]);

  async function handleCreateDraftFromThis() {
    if (!result.data?.set) return;
    setCreatingDraft(true);
    try {
      const resp = await configurationSets.createDraftVersion(result.data.set.id, {
        sourceVersionId: result.data.version.id,
      });
      toast.success(t('configuration.draftCreated', 'Draft version created successfully.'));
      navigate(`/configurations/versions/${resp.data.id}/edit${query}`);
    } catch (e) {
      result.setError(e);
    } finally {
      setCreatingDraft(false);
    }
  }

  async function handleDeleteDraft() {
    if (!result.data?.version) return;
    setDeletingDraft(true);
    try {
      const setId = result.data.version.configurationSetId;
      const setVersions = await configurationSets.listConfigurationVersions(setId);
      await configurationVersions.deleteConfigurationVersion(Number(versionId));
      toast.success(t('configuration.draftDeleted', 'Draft configuration deleted successfully.'));
      if (setVersions.data.length <= 1) {
        navigate(`/configurations${query}`);
      } else {
        navigate(`/configurations/sets/${setId}${query}`);
      }
    } catch (e) {
      result.setError(e);
      setDeleteModalOpened(false);
    } finally {
      setDeletingDraft(false);
    }
  }

  function selectSection(id: number) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      next.set('section', String(id));
      return next;
    });
  }
  return (
    <Container size="xl" ml={0} py="xl">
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
        <Group justify="space-between" align="flex-start" wrap="wrap" gap="md">
          <Stack gap="xs">
            <Group align="center" gap="sm">
              <Title>
                {t('configuration.version')} {result.data?.version.versionNumber}
              </Title>
              {result.data?.version && (
                <Badge
                  color={
                    result.data.version.status === 'PUBLISHED'
                      ? 'green'
                      : result.data.version.status === 'DRAFT'
                        ? 'yellow'
                        : 'gray'
                  }
                >
                  {result.data.version.status}
                </Badge>
              )}
              {result.data?.set &&
                (result.data.set.deviceFamilyId != null ? (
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
                  {targetName ??
                    (result.data.set.deviceFamilyId != null
                      ? `#${result.data.set.deviceFamilyId}`
                      : `#${result.data.set.deviceTypeId}`)}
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
                to={`/configurations/preview?${result.data.set?.deviceFamilyId != null ? `deviceFamily=${result.data.set.deviceFamilyId}` : `deviceType=${result.data.set?.deviceTypeId}`}`}
              >
                {t('configuration.previewWorkflow', 'Preview workflow')}
              </Button>
              {writable && (
                <>
                  <Button
                    color="red"
                    variant="subtle"
                    size="sm"
                    onClick={() => setDeleteModalOpened(true)}
                  >
                    {t('configuration.deleteDraft', 'Delete draft')}
                  </Button>
                  <Button color="green" size="sm" onClick={() => setPublishModalOpened(true)}>
                    {t('configuration.reviewAndPublish', 'Review Impact & Publish')}
                  </Button>
                </>
              )}
            </Group>
          )}
        </Group>

        {result.loading && <Text>{t('busy')}</Text>}
        <Message error={result.error} retry={() => void result.reload()} />
        {result.data && (
          <>
            {result.data.version.status === 'PUBLISHED' && (
              <Alert
                color="green"
                variant="light"
                title={t('configuration.publishedVersionTitle', 'Published Version (Read-Only)')}
              >
                <Group justify="space-between" align="center" wrap="wrap" gap="sm">
                  <Text size="sm">
                    {t(
                      'configuration.publishedVersionDesc',
                      'This version is active in production. Create a new draft version to make changes.',
                    )}
                  </Text>
                  {capabilities.canWriteSet(result.data.set) && (
                    <Button
                      size="xs"
                      color="teal"
                      loading={creatingDraft}
                      onClick={() => void handleCreateDraftFromThis()}
                    >
                      {t(
                        'configuration.createDraftFromVersion',
                        'Create New Draft from this Version',
                      )}
                    </Button>
                  )}
                </Group>
              </Alert>
            )}

            {result.data.version.status === 'RETIRED' && (
              <Alert
                color="gray"
                variant="light"
                title={t('configuration.archivedVersionTitle', 'Archived Version (Read-Only)')}
              >
                <Text size="sm">
                  {t(
                    'configuration.archivedVersionDesc',
                    'This version is archived and cannot be modified.',
                  )}
                </Text>
              </Alert>
            )}

            {result.data.version.status === 'DRAFT' && (
              <Alert
                color="yellow"
                variant="light"
                title={t('configuration.draftVersionTitle', 'Draft Version (In Progress)')}
              >
                <Group justify="space-between" align="center" wrap="wrap" gap="sm">
                  <Text size="sm">
                    {t(
                      'configuration.draftVersionDesc',
                      'This version is currently being edited and is not yet active in production.',
                    )}
                  </Text>
                  {writable && (
                    <Button
                      size="xs"
                      color="red"
                      variant="subtle"
                      onClick={() => setDeleteModalOpened(true)}
                    >
                      {t('configuration.deleteDraft', 'Delete draft')}
                    </Button>
                  )}
                </Group>
              </Alert>
            )}

            <Group>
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
                            {item.prompt && <Text>{item.prompt}</Text>}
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
        {writable && result.data && (
          <Modal
            opened={deleteModalOpened}
            onClose={() => setDeleteModalOpened(false)}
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
                  onClick={() => setDeleteModalOpened(false)}
                  disabled={deletingDraft}
                >
                  {t('cancel', 'Cancel')}
                </Button>
                <Button color="red" loading={deletingDraft} onClick={() => void handleDeleteDraft()}>
                  {t('delete', 'Delete')}
                </Button>
              </Group>
            </Stack>
          </Modal>
        )}
        {writable && result.data && (
          <Modal
            opened={publishModalOpened}
            onClose={() => setPublishModalOpened(false)}
            title={t('publication.title', 'Publication impact')}
            size="lg"
          >
            <PublicationReview
              key={`modal-${result.data.version.id}`}
              setId={result.data.version.configurationSetId}
              versionId={result.data.version.id}
              onPublished={() => {
                setPublishModalOpened(false);
                toast.success(
                  t('configuration.versionPublished', 'Version published successfully.'),
                );
                void result.reload();
              }}
            />
          </Modal>
        )}
      </Stack>
    </Container>
  );
}
