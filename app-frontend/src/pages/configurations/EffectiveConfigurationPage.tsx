import { useEffect, useState } from 'react';
import { Alert, Button, Container, Group, Select, Stack, Text, Title } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';
import axios from 'axios';
import type { ResolvedWorkflowSnapshot, DeviceType, Organization, User } from '@api/model';
import { useAuth } from '../../context/useAuth';
import { appServerApi } from '../../services/api';
import { deviceTypesService } from '../../services/device-types.service';
import { usersService } from '../../services/users.service';

export default function EffectiveConfigurationPage() {
  const { user, loading: authLoading, initialized, login } = useAuth();
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const typeId = params.get('type') ?? '';
  const organizationId = params.get('organization') ?? '';
  const admin = !!user?.hasRole('administrator');
  const supervisor = !!user?.hasRole('supervisor');
  const [references, setReferences] = useState<{
    types: DeviceType[];
    organizations: Organization[];
    identity?: User;
  }>();
  const [result, setResult] = useState<{ key: string; value: ResolvedWorkflowSnapshot }>();
  const [loadingReferences, setLoadingReferences] = useState(false);
  const [loadingResult, setLoadingResult] = useState(false);
  const [referenceError, setReferenceError] = useState<unknown>();
  const [resultError, setResultError] = useState<unknown>();
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    if (!user || (!admin && !supervisor)) return;
    let active = true;
    setLoadingReferences(true);
    setReferenceError(undefined);
    setReferences(undefined);
    Promise.all([
      deviceTypesService.searchDeviceTypes(),
      admin
        ? appServerApi.organizations.listOrganizations().then((response) => response.data)
        : Promise.resolve([]),
      admin ? Promise.resolve(undefined) : usersService.whoAmI(),
    ])
      .then(([types, organizations, identity]) => {
        if (active) setReferences({ types, organizations, identity });
      })
      .catch((error: unknown) => {
        if (active) setReferenceError(error);
      })
      .finally(() => {
        if (active) setLoadingReferences(false);
      });
    return () => {
      active = false;
    };
  }, [user, admin, supervisor, retry]);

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

  useEffect(() => {
    if (!ready || !selectedType?.id) return;
    let active = true;
    setLoadingResult(true);
    setResultError(undefined);
    setResult(undefined);
    deviceTypesService
      .getEffectiveConfiguration(selectedType.id, admin ? selectedOrganization?.id : undefined)
      .then((value) => {
        if (active) setResult({ key, value });
      })
      .catch((error: unknown) => {
        if (active) setResultError(error);
      })
      .finally(() => {
        if (active) setLoadingResult(false);
      });
    return () => {
      active = false;
    };
  }, [ready, selectedType?.id, selectedOrganization?.id, admin, key, retry]);

  function update(name: string, value: string | null) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (value) next.set(name, value);
      else next.delete(name);
      return next;
    });
  }

  if (authLoading || !initialized)
    return (
      <Container>
        <Text>{t('busy')}</Text>
      </Container>
    );
  if (!user)
    return (
      <Container>
        <Button onClick={() => void login()}>{t('logIn')}</Button>
      </Container>
    );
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
  const configuration = ready && result?.key === key ? result.value : undefined;

  return (
    <Container size="lg" py="lg">
      <Stack>
        <Title order={1}>{t('configuration.effective', 'Effective configuration')}</Title>
        <Group align="end">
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
            />
          )}
        </Group>
        {(loadingReferences || (ready && loadingResult)) && <Text role="status">{t('busy')}</Text>}
        {!!error && (
          <Alert color="red" role="alert">
            {t(errorMessage)}{' '}
            <Button size="xs" onClick={() => setRetry((n) => n + 1)}>
              {t('configuration.retry')}
            </Button>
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
          <Stack>
            <Title order={2}>{t('effectiveView.context')}</Title>
            <Text>
              {t('configuration.deviceType')}: {selectedType?.displayName ?? typeId}
            </Text>
            <Text>
              {t('configuration.organization')}:{' '}
              {admin
                ? selectedOrganization?.displayName
                : (ownOrganization?.displayName ?? ownOrganization?.id)}
            </Text>
            <Title order={3}>{t('effectiveView.sources')}</Title>
            {configuration.global && <Text>GLOBAL: {configuration.global.versionId}</Text>}
            {configuration.organization && <Text>ORGANIZATION: {configuration.organization.versionId}</Text>}
            {configuration.sections.length === 0 && (
              <Text>{t('effectiveView.emptySections')}</Text>
            )}
            {configuration.sections.map((section) => (
              <Stack key={section.occurrenceId} gap="xs">
                <Title order={3}>{section.displayName}</Title>
                <Text>Phase: {section.phase}</Text>
                {section.scrapCutoff != null && <Text>Scrap cutoff: {section.scrapCutoff}</Text>}
                {section.escalationCutoff != null && <Text>Escalation cutoff: {section.escalationCutoff}</Text>}
                <Text>Scrap on all scored rules fail: {String(section.scrapOnAllScoredRulesFail)}</Text>
                {section.rules.length === 0 && <Text>{t('effectiveView.emptyRules')}</Text>}
                {section.rules.map((rule) => (
                  <Stack key={rule.ruleId} gap={0}>
                    <Text fw={600}>{rule.displayName}</Text>
                    <Text>{t('configuration.ruleKey')}: {rule.ruleId}</Text>
                    <Text>{t('configuration.ruleType')}: {rule.type}</Text>
                    <Text>Weight: {rule.weight}</Text>
                    {rule.instructions && <Text>{rule.instructions}</Text>}
                    {rule.hazardousAnswer && <Text>Hazardous answer: {rule.hazardousAnswer}</Text>}
                    {rule.safetyPriority && <Text>Safety priority: {rule.safetyPriority}</Text>}
                  </Stack>
                ))}
              </Stack>
            ))}
          </Stack>
        )}
      </Stack>
    </Container>
  );
}
