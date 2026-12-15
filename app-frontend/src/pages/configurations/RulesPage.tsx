import { useCallback, useMemo } from 'react';
import {
  Alert,
  Button,
  Container,
  Group,
  Stack,
  Tabs,
  Text,
  TextInput,
  Title,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';
import axios from 'axios';
import { useAuth } from '../../context/useAuth';
import { rulesCatalog, riskManagement } from '../../services/configurations.service';
import { deviceFamiliesService } from '../../services/device-families.service';
import { useDebouncedSearch } from '../../hooks/useDebouncedSearch';
import { useRequest } from './useRequest';
import { RulesTable } from './RulesTable';

export default function RulesPage() {
  const { user } = useAuth();
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const search = params.get('search') ?? '';
  const authenticated = !!user;

  const validTypes = ['SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION'];
  const rawType = params.get('type');
  const activeTab = validTypes.includes(rawType ?? '') ? rawType! : 'SAFETY_GATE';

  const loadRules = useCallback(() => rulesCatalog.listRules().then(({ data }) => data), []);
  const { data: rules, loading, error, reload } = useRequest(loadRules, authenticated);

  const loadRiskCharacteristics = useCallback(
    () => riskManagement.listRiskManagementCharacteristics().then(({ data }) => data),
    [],
  );
  const { data: riskCharacteristics } = useRequest(loadRiskCharacteristics, authenticated);

  const loadDeviceFamilies = useCallback(() => deviceFamiliesService.searchDeviceFamilies(), []);
  const { data: deviceFamilies } = useRequest(loadDeviceFamilies, authenticated);

  function update(key: string, value: string | null) {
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
    onSearchChange: (value) => update('search', value),
  });

  const handleTabChange = (value: string | null) => {
    if (value) {
      update('type', value);
    }
  };

  const effectiveSearch = search.trim().length >= 2 ? search.trim().toLocaleLowerCase() : '';
  const filtered = rules?.filter(
    (rule) =>
      !effectiveSearch ||
      `${rule.displayName} ${rule.ruleKey}`.toLocaleLowerCase().includes(effectiveSearch),
  );

  const safetyGateRules = useMemo(
    () =>
      (filtered?.filter((r) => r.ruleType === 'SAFETY_GATE') ?? [])
        .slice()
        .sort((a, b) => (a.displayName ?? '').localeCompare(b.displayName ?? '')),
    [filtered],
  );

  const inspectionPointRules = useMemo(
    () =>
      (filtered?.filter((r) => r.ruleType === 'INSPECTION_POINT') ?? [])
        .slice()
        .sort((a, b) => (a.displayName ?? '').localeCompare(b.displayName ?? '')),
    [filtered],
  );

  const approvedActionRules = useMemo(
    () =>
      (filtered?.filter((r) => r.ruleType === 'APPROVED_ACTION') ?? [])
        .slice()
        .sort((a, b) => (a.displayName ?? '').localeCompare(b.displayName ?? '')),
    [filtered],
  );

  if (!user) return null;

  const errorMessage =
    axios.isAxiosError(error) && error.response?.status === 403
      ? 'configuration.denied'
      : axios.isAxiosError(error) && error.response?.status === 400
        ? 'configuration.validation'
        : 'configuration.network';

  return (
    <Container size="xxl" ml={0} py="lg">
      <Stack>
        <Title order={1}>{t('configuration.rules')}</Title>
        <Group align="end">
          <TextInput
            label={t('ruleCatalog.search')}
            value={searchInput}
            onChange={(e) => handleSearchChange(e.currentTarget.value)}
          />
        </Group>
        {loading && <Text role="status">{t('busy')}</Text>}
        {!!error && (
          <Alert color="red" role="alert">
            {t(errorMessage)}{' '}
            <Button size="xs" onClick={() => void reload()}>
              {t('configuration.retry')}
            </Button>
          </Alert>
        )}
        {filtered &&
          (filtered.length === 0 ? (
            <Text>{t('ruleCatalog.empty')}</Text>
          ) : (
            <Tabs value={activeTab} onChange={handleTabChange}>
              <Tabs.List>
                <Tabs.Tab value="SAFETY_GATE">
                  {t('configuration.ruleTypes.SAFETY_GATE', 'Safety Gate')}
                </Tabs.Tab>
                <Tabs.Tab value="INSPECTION_POINT">
                  {t('configuration.ruleTypes.INSPECTION_POINT', 'Inspection Point')}
                </Tabs.Tab>
                <Tabs.Tab value="APPROVED_ACTION">
                  {t('configuration.ruleTypes.APPROVED_ACTION', 'Approved Action')}
                </Tabs.Tab>
              </Tabs.List>

              <Tabs.Panel value="SAFETY_GATE" pt="md">
                <RulesTable
                  rules={safetyGateRules}
                  ruleType="SAFETY_GATE"
                  riskCharacteristics={riskCharacteristics}
                  deviceFamilies={deviceFamilies}
                />
              </Tabs.Panel>

              <Tabs.Panel value="INSPECTION_POINT" pt="md">
                <RulesTable
                  rules={inspectionPointRules}
                  ruleType="INSPECTION_POINT"
                  riskCharacteristics={riskCharacteristics}
                  deviceFamilies={deviceFamilies}
                />
              </Tabs.Panel>

              <Tabs.Panel value="APPROVED_ACTION" pt="md">
                <RulesTable
                  rules={approvedActionRules}
                  ruleType="APPROVED_ACTION"
                  riskCharacteristics={riskCharacteristics}
                  deviceFamilies={deviceFamilies}
                />
              </Tabs.Panel>
            </Tabs>
          ))}
      </Stack>
    </Container>
  );
}
