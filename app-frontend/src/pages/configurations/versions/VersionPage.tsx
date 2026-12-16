import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  Alert,
  Badge,
  Breadcrumbs,
  Button,
  Container,
  Group,
  Modal,
  Stack,
  Text,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { toast } from 'react-toastify';
import { useAuth } from '../../../context/useAuth';
import { configurationSets, configurationVersions } from '../../../services/configurations.service';
import { deviceTypesService } from '../../../services/device-types.service';
import { deviceFamiliesService } from '../../../services/device-families.service';
import { useRequest } from '../hooks/useRequest';
import { useCapabilities } from '../hooks/useCapabilities';
import { Message } from '../utils/errorHandling';
import { PublicationReview } from './components/PublicationReview';
import { VersionSettingsCard } from './components/VersionSettingsCard';
import { fromConfigurationSectionRule, RuleCard } from '../components/RuleCard';
import { SectionCard } from '../components/SectionCard';

export function VersionPage() {
  const { user } = useAuth();
  const capabilities = useCapabilities();
  const { t } = useTranslation();
  const { versionId } = useParams();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [targetName, setTargetName] = useState<string | null>(null);
  const [creatingDraft, setCreatingDraft] = useState(false);
  const [publishModalOpened, setPublishModalOpened] = useState(false);
  const [deleteModalOpened, setDeleteModalOpened] = useState(false);
  const [deletingDraft, setDeletingDraft] = useState(false);
  const [collapsedSections, setCollapsedSections] = useState<Record<number, boolean>>({});

  const load = useCallback(async () => {
    const version = (await configurationVersions.getConfigurationVersion(Number(versionId))).data;
    const sets = (await configurationSets.listConfigurationSets()).data;
    return { version, set: sets.find((s) => s.id === version.configurationSetId) };
  }, [versionId]);
  const result = useRequest(load, !!user && !!versionId);
  const query = params.toString() ? `?${params}` : '';
  const writable =
    result.data?.version.status === 'DRAFT' && capabilities.canWriteSet(result.data.set);

  const handleExpandAll = useCallback(() => {
    setCollapsedSections({});
  }, []);

  const handleCollapseAll = useCallback(() => {
    if (!result.data?.version.sections) return;
    const allCollapsed: Record<number, boolean> = {};
    for (const section of result.data.version.sections) {
      allCollapsed[section.id] = true;
    }
    setCollapsedSections(allCollapsed);
  }, [result.data?.version.sections]);

  const toggleSection = (id: number) => {
    setCollapsedSections((prev) => ({
      ...prev,
      [id]: !prev[id],
    }));
  };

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
              <Stack gap="md">
                <Group justify="space-between" align="center" wrap="wrap" gap="md">
                  <Title order={2}>{t('configuration.sections')}</Title>
                  <Group gap="xs">
                    <Button size="xs" variant="subtle" onClick={handleExpandAll}>
                      {t('effectiveView.expandAll', 'Expand all')}
                    </Button>
                    <Button size="xs" variant="subtle" onClick={handleCollapseAll}>
                      {t('effectiveView.collapseAll', 'Collapse all')}
                    </Button>
                  </Group>
                </Group>
                {[...result.data.version.sections]
                  .sort((a, b) => a.sortOrder - b.sortOrder)
                  .map((section) => (
                    <SectionCard
                      key={section.id}
                      displayName={section.sectionDefinitionKey}
                      sortOrder={section.sortOrder}
                      required={section.required}
                      overrideMode={section.overrideMode}
                      rulesCount={section.rules.length}
                      scoreLowerCutoff={section.scoreLowerCutoff}
                      scoreUpperCutoff={section.scoreUpperCutoff}
                      scrapOnAllScoredRulesFail={section.scrapOnAllScoredRulesFail}
                      booleanCutoffFormat="yesNo"
                      isCollapsed={!!collapsedSections[section.id]}
                      onToggleCollapse={() => toggleSection(section.id)}
                    >
                      <Stack gap="sm">
                        {section.rules.length === 0 && (
                          <Text>{t('configuration.emptyRules')}</Text>
                        )}
                        {section.rules.map((sectionRule) => (
                          <RuleCard
                            key={sectionRule.rule.id}
                            rule={fromConfigurationSectionRule(sectionRule)}
                            inlineKey
                          />
                        ))}
                      </Stack>
                    </SectionCard>
                  ))}
              </Stack>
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
