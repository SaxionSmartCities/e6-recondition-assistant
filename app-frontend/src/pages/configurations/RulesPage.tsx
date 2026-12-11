import { useEffect, useState } from 'react';
import { Alert, Button, Container, Grid, Group, Select, Stack, Text, TextInput, Title } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';
import axios from 'axios';
import type { ConfigurationRuleRead } from '@api/model';
import { useAuth } from '../../context/useAuth';
import { rulesCatalog } from '../../services/configurations.service';

export default function RulesPage() {
  const { user, loading: authLoading, initialized, login } = useAuth();
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const search = params.get('search') ?? '';
  const scope = params.get('scope') ?? '';
  const organization = params.get('organization') ?? '';
  const family = params.get('family') ?? '';
  const type = params.get('type') ?? '';
  const selected = params.get('rule') ?? '';
  const [rules, setRules] = useState<ConfigurationRuleRead[]>();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<unknown>();
  const [retry, setRetry] = useState(0);
  const authenticated = !!user;

  useEffect(() => {
    if (!authenticated) return;
    let active = true;
    setLoading(true); setError(undefined); setRules(undefined);
    rulesCatalog.listRules(
      (scope || undefined) as 'GLOBAL' | 'ORGANIZATION' | undefined,
      organization ? Number(organization) : undefined,
      family ? Number(family) : undefined,
      (type || undefined) as 'SAFETY_GATE' | 'INSPECTION_POINT' | 'APPROVED_ACTION' | undefined,
    ).then(({ data }) => { if (active) setRules(data); })
      .catch((e: unknown) => { if (active) setError(e); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [authenticated, scope, organization, family, type, retry]);

  function update(key: string, value: string | null) {
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (value) next.set(key, value); else next.delete(key);
      return next;
    });
  }

  if (authLoading || !initialized) return <Container><Text>{t('busy')}</Text></Container>;
  if (!user) return <Container><Button onClick={() => void login()}>{t('logIn')}</Button></Container>;

  const filtered = rules?.filter((rule) => `${rule.displayName} ${rule.ruleKey}`.toLocaleLowerCase().includes(search.trim().toLocaleLowerCase()));
  const detail = filtered?.find((rule) => String(rule.id) === selected);
  const errorMessage = axios.isAxiosError(error) && error.response?.status === 403 ? 'configuration.denied'
    : axios.isAxiosError(error) && error.response?.status === 400 ? 'configuration.validation' : 'configuration.network';

  return <Container size="lg" py="lg"><Stack>
    <Title order={1}>{t('configuration.rules')}</Title>
    <Group align="end">
      <TextInput label={t('ruleCatalog.search')} value={search} onChange={(e) => update('search', e.currentTarget.value)} />
      <Select label={t('configuration.scope')} clearable value={scope || null} onChange={(value) => update('scope', value)} data={['GLOBAL', 'ORGANIZATION']} />
      <TextInput label={t('ruleCatalog.organizationId')} type="number" min={1} value={organization} onChange={(e) => update('organization', e.currentTarget.value)} />
      <TextInput label={t('ruleCatalog.familyId')} type="number" min={1} value={family} onChange={(e) => update('family', e.currentTarget.value)} />
      <Select label={t('configuration.ruleType')} clearable value={type || null} onChange={(value) => update('type', value)} data={['SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION']} />
    </Group>
    {loading && <Text role="status">{t('busy')}</Text>}
    {!!error && <Alert color="red" role="alert">{t(errorMessage)} <Button size="xs" onClick={() => setRetry((n) => n + 1)}>{t('configuration.retry')}</Button></Alert>}
    {filtered && <Grid>
      <Grid.Col span={{ base: 12, md: 5 }}><Stack>
        {filtered.length === 0 && <Text>{t('ruleCatalog.empty')}</Text>}
        {filtered.map((rule) => <Button key={rule.id} variant={detail?.id === rule.id ? 'filled' : 'light'} aria-pressed={detail?.id === rule.id} onClick={() => update('rule', String(rule.id))}>{rule.displayName}</Button>)}
      </Stack></Grid.Col>
      <Grid.Col span={{ base: 12, md: 7 }}>
        {!detail ? <Text>{t(selected ? 'ruleCatalog.unavailable' : 'ruleCatalog.select')}</Text> : <Stack>
          <Title order={2}>{detail.displayName}</Title>
          <Text>{t('configuration.ruleKey')}: {detail.ruleKey}</Text>
          <Text>{t('configuration.ruleType')}: {detail.ruleType}</Text>
          <Text>{t('configuration.safetyRelated', 'Safety-related')}: {t(detail.safetyRelated ? 'configuration.yes' : 'configuration.no')}</Text>
          <Text>{t('ruleCatalog.ownership')}: {detail.organizationId != null ? t('ruleCatalog.organizationOwned') : t('ruleCatalog.globalOwned')}</Text>
          <Text>{t('configuration.organization')}: {detail.organizationId ?? '—'}</Text>
          <Text>{t('ruleCatalog.globalApplicability')}: {t(detail.global ? 'configuration.yes' : 'configuration.no')}</Text>
          <Text>{t('ruleCatalog.familyId')}: {detail.deviceFamilyId ?? '—'}</Text>
          <Text>{t('configuration.description')}: {detail.description ?? '—'}</Text>
          {detail.scrapOnFailure && <Text>{t('configuration.scrapOnFailure')}: {t('configuration.yes')}</Text>}
          {detail.handlingInstructions && <Text>{t('configuration.handlingInstructions')}: {detail.handlingInstructions}</Text>}
          {detail.hazardousAnswer && <Text>{t('configuration.hazardousAnswer')}: {detail.hazardousAnswer}</Text>}
          {detail.safetyPriority && <Text>{t('configuration.safetyPriority')}: {detail.safetyPriority}</Text>}
          {detail.photoRequired && <Text>{t('configuration.photoRequired')}: {t('configuration.yes')}</Text>}
          {detail.lockJobOnUnacceptableOutcome && <Text>{t('configuration.lockJobOnUnacceptableOutcome')}: {t('configuration.yes')}</Text>}
          {detail.fixable && <Text>{t('configuration.fixable')}: {t('configuration.yes')}{detail.correctiveAction ? ` (${detail.correctiveAction})` : ''}</Text>}
          <Text>{t('ruleCatalog.recordVersion')}: {detail.recordVersion}</Text>
        </Stack>}
      </Grid.Col>
    </Grid>}
  </Stack></Container>;
}
