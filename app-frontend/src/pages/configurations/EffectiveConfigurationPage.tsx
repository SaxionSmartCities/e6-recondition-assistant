import { useCallback, useMemo, useState } from 'react';
import {
  Alert,
  Badge,
  Button,
  Card,
  Code,
  Container,
  Divider,
  Group,
  Paper,
  Select,
  Skeleton,
  Stack,
  Switch,
  Text,
  TextInput,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { Link, useSearchParams } from 'react-router-dom';
import axios from 'axios';
import { toast } from 'react-toastify';
import {
  ChevronDownIcon,
  ChevronUpIcon,
  ClipboardDocumentIcon,
  MagnifyingGlassIcon,
  PlayIcon,
} from '@heroicons/react/24/outline';
import { useAuth } from '../../context/useAuth';
import { appServerApi } from '../../services/api';
import { deviceTypesService } from '../../services/device-types.service';
import { usersService } from '../../services/users.service';
import { useRequest } from './useRequest';

function phaseColor(phase: string): string {
  switch (phase) {
    case 'SAFETY_CHECK':
      return 'orange';
    case 'INSPECTION':
      return 'blue';
    case 'ACTION':
      return 'teal';
    default:
      return 'gray';
  }
}

function ruleTypeColor(type: string): string {
  switch (type) {
    case 'SAFETY_GATE':
      return 'red';
    case 'INSPECTION_POINT':
      return 'blue';
    case 'APPROVED_ACTION':
      return 'teal';
    default:
      return 'gray';
  }
}

export default function EffectiveConfigurationPage() {
  const { user } = useAuth();
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const typeId = params.get('type') ?? '';
  const organizationId = params.get('organization') ?? '';
  const admin = !!user?.hasRole('administrator');
  const supervisor = !!user?.hasRole('supervisor');

  const [searchQuery, setSearchQuery] = useState('');
  const [ruleTypeFilter, setRuleTypeFilter] = useState('ALL');
  const [safetyCriticalOnly, setSafetyCriticalOnly] = useState(false);
  const [collapsedSections, setCollapsedSections] = useState<Record<string, boolean>>({});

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

  const toggleSection = useCallback((occurrenceId: string) => {
    setCollapsedSections((prev) => ({
      ...prev,
      [occurrenceId]: !prev[occurrenceId],
    }));
  }, []);

  const handleExpandAll = useCallback(() => {
    setCollapsedSections({});
  }, []);

  const handleCollapseAll = useCallback(() => {
    if (!configuration) return;
    const allCollapsed: Record<string, boolean> = {};
    for (const section of configuration.sections) {
      allCollapsed[section.occurrenceId] = true;
    }
    setCollapsedSections(allCollapsed);
  }, [configuration]);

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

  const normalizedQuery = searchQuery.trim().toLowerCase();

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

            {configuration.sections.length > 0 && (
              <Paper withBorder p="sm" radius="md" shadow="xs">
                <Group justify="space-between" align="center" wrap="wrap" gap="md">
                  <Group gap="sm" style={{ flex: 1, minWidth: 280 }} wrap="wrap">
                    <TextInput
                      placeholder={t('effectiveView.searchPlaceholder', 'Search sections and rules...')}
                      leftSection={<MagnifyingGlassIcon style={{ width: 16, height: 16 }} />}
                      value={searchQuery}
                      onChange={(e) => setSearchQuery(e.currentTarget.value)}
                      style={{ minWidth: 220, flex: 1 }}
                    />
                    <Select
                      value={ruleTypeFilter}
                      onChange={(val) => setRuleTypeFilter(val ?? 'ALL')}
                      data={[
                        { value: 'ALL', label: t('effectiveView.allRuleTypes', 'All rule types') },
                        { value: 'SAFETY_GATE', label: t('configuration.ruleTypes.SAFETY_GATE', 'Safety Gate') },
                        { value: 'INSPECTION_POINT', label: t('configuration.ruleTypes.INSPECTION_POINT', 'Inspection Point') },
                        { value: 'APPROVED_ACTION', label: t('configuration.ruleTypes.APPROVED_ACTION', 'Approved Action') },
                      ]}
                      style={{ width: 180 }}
                    />
                    <Switch
                      label={t('effectiveView.urgentOnly', 'Safety critical only')}
                      checked={safetyCriticalOnly}
                      onChange={(e) => setSafetyCriticalOnly(e.currentTarget.checked)}
                    />
                  </Group>
                  <Group gap="xs">
                    <Button size="xs" variant="subtle" onClick={handleExpandAll}>
                      {t('effectiveView.expandAll', 'Expand all')}
                    </Button>
                    <Button size="xs" variant="subtle" onClick={handleCollapseAll}>
                      {t('effectiveView.collapseAll', 'Collapse all')}
                    </Button>
                  </Group>
                </Group>
              </Paper>
            )}

            {configuration.sections.length === 0 && <Text>{t('effectiveView.emptySections')}</Text>}

            {configuration.sections.map((section) => {
              const isCollapsed = !!collapsedSections[section.occurrenceId];
              const sectionMatches = normalizedQuery
                ? section.displayName.toLowerCase().includes(normalizedQuery) ||
                  section.sectionKey.toLowerCase().includes(normalizedQuery)
                : false;

              const filteredRules = section.rules.filter((rule) => {
                if (ruleTypeFilter !== 'ALL' && rule.type !== ruleTypeFilter) return false;
                if (
                  safetyCriticalOnly &&
                  rule.safetyPriority !== 'URGENT' &&
                  !rule.hazardousAnswer &&
                  !rule.scrapOnFailure
                ) {
                  return false;
                }
                if (normalizedQuery && !sectionMatches) {
                  const matchName = rule.displayName.toLowerCase().includes(normalizedQuery);
                  const matchId = rule.ruleId.toLowerCase().includes(normalizedQuery);
                  const matchInst = rule.instructions?.toLowerCase().includes(normalizedQuery);
                  if (!matchName && !matchId && !matchInst) return false;
                }
                return true;
              });

              return (
                <Card key={section.occurrenceId} withBorder radius="md" p="md" shadow="xs">
                  <Stack gap="md">
                    <Group justify="space-between" align="flex-start" wrap="wrap">
                      <Group gap="sm" wrap="wrap">
                        <Title order={3}>{section.displayName}</Title>
                        <Badge color={phaseColor(section.phase)} variant="light">
                          Phase: {section.phase}
                        </Badge>
                        <Code>{section.occurrenceId}</Code>
                        <Badge variant="outline" color="gray">
                          {section.rules.length} {t('configuration.rules', 'Rules')}
                        </Badge>
                      </Group>
                      <Group gap="xs" wrap="wrap">
                        {section.scrapCutoff != null && (
                          <Badge color="red" variant="light">
                            Scrap cutoff: {section.scrapCutoff}
                          </Badge>
                        )}
                        {section.escalationCutoff != null && (
                          <Badge color="yellow" variant="light">
                            Escalation cutoff: {section.escalationCutoff}
                          </Badge>
                        )}
                        <Badge color="gray" variant="light">
                          Scrap on all scored rules fail: {String(section.scrapOnAllScoredRulesFail)}
                        </Badge>
                        <Button
                          variant="subtle"
                          size="xs"
                          onClick={() => toggleSection(section.occurrenceId)}
                          rightSection={
                            isCollapsed ? (
                              <ChevronDownIcon style={{ width: 14, height: 14 }} />
                            ) : (
                              <ChevronUpIcon style={{ width: 14, height: 14 }} />
                            )
                          }
                        >
                          {isCollapsed
                            ? t('effectiveView.expand', 'Expand')
                            : t('effectiveView.collapse', 'Collapse')}
                        </Button>
                      </Group>
                    </Group>

                    {!isCollapsed && (
                      <Stack gap="sm">
                        {section.rules.length === 0 && <Text>{t('effectiveView.emptyRules')}</Text>}
                        {section.rules.length > 0 && filteredRules.length === 0 && (
                          <Text c="dimmed" fs="italic">
                            {t('effectiveView.noMatchingRules', 'No rules match the current filters.')}
                          </Text>
                        )}
                        {filteredRules.map((rule) => (
                          <Paper key={rule.ruleId} withBorder p="sm" radius="sm">
                            <Stack gap="xs">
                              <Group justify="space-between" align="flex-start" wrap="wrap">
                                <Stack gap={2}>
                                  <Text fw={600}>{rule.displayName}</Text>
                                  <Text size="xs" c="dimmed">
                                    {t('configuration.ruleKey')}: <Code>{rule.ruleId}</Code>
                                  </Text>
                                </Stack>
                                <Group gap="xs" wrap="wrap">
                                  <Badge color={ruleTypeColor(rule.type)} variant="filled">
                                    {t('configuration.ruleType')}: {rule.type}
                                  </Badge>
                                  <Badge variant="outline" color="gray">
                                    Weight: {rule.weight}
                                  </Badge>
                                  {rule.hazardousAnswer && (
                                    <Badge color="red" variant="outline">
                                      Hazardous answer: {rule.hazardousAnswer}
                                    </Badge>
                                  )}
                                  {rule.safetyPriority && (
                                    <Badge
                                      color={rule.safetyPriority === 'URGENT' ? 'red' : 'blue'}
                                      variant={rule.safetyPriority === 'URGENT' ? 'filled' : 'light'}
                                    >
                                      Safety priority: {rule.safetyPriority}
                                    </Badge>
                                  )}
                                  {rule.scrapOnFailure && (
                                    <Badge color="red" variant="filled">
                                      Scrap on failure
                                    </Badge>
                                  )}
                                </Group>
                              </Group>

                              {rule.instructions && (
                                <Paper withBorder p="xs" bg="var(--mantine-color-gray-0)" radius="xs">
                                  <Text size="sm">{rule.instructions}</Text>
                                </Paper>
                              )}

                              {rule.handlingInstructions && (
                                <Text size="xs" c="red.8" fw={500}>
                                  {rule.handlingInstructions}
                                </Text>
                              )}
                            </Stack>
                          </Paper>
                        ))}
                      </Stack>
                    )}
                  </Stack>
                </Card>
              );
            })}
          </Stack>
        )}
      </Stack>
    </Container>
  );
}
