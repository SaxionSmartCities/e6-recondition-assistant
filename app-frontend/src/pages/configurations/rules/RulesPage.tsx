import { useCallback, useMemo, useState } from 'react';
import {
  ActionIcon,
  Alert,
  Button,
  Container,
  Group,
  Modal,
  Stack,
  Switch,
  Tabs,
  Text,
  TextInput,
  Title,
} from '@mantine/core';
import { TrashIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';
import axios from 'axios';
import { toast } from 'react-toastify';
import type { ConfigurationRuleRead } from '@api/model';
import { useAuth } from '../../../context/useAuth';
import { rulesCatalog, riskManagement } from '../../../services/configurations.service';
import { deviceFamiliesService } from '../../../services/device-families.service';
import { useDebouncedSearch } from '../../../hooks/useDebouncedSearch';
import { useRequest } from '../hooks/useRequest';
import { fromConfigurationRule, RuleCard } from '../components/RuleCard';

export default function RulesPage() {
  const { user } = useAuth();
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const search = params.get('search') ?? '';
  const includeRetired = params.get('retired') === 'true';
  const authenticated = !!user;

  const [ruleToDelete, setRuleToDelete] = useState<ConfigurationRuleRead | null>(null);
  const [deletingRule, setDeletingRule] = useState(false);

  const validTypes = ['SAFETY_GATE', 'INSPECTION_POINT', 'APPROVED_ACTION'];
  const rawType = params.get('type');
  const activeTab = validTypes.includes(rawType ?? '') ? rawType! : 'SAFETY_GATE';

  const loadRules = useCallback(
    () =>
      rulesCatalog
        .listRules(undefined, undefined, undefined, undefined, includeRetired)
        .then(({ data }) => data),
    [includeRetired],
  );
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

  async function handleDeleteRule() {
    if (!ruleToDelete) return;
    setDeletingRule(true);
    try {
      await rulesCatalog.deleteRule(ruleToDelete.id);
      toast.success(t('ruleCatalog.ruleDeleted', 'Rule removed successfully.'));
      setRuleToDelete(null);
      await reload();
    } catch (err: unknown) {
      if (axios.isAxiosError(err) && err.response?.status === 409) {
        toast.error(
          t(
            'ruleCatalog.ruleInUse',
            'Cannot remove rule: it is currently in use in an active or draft configuration.',
          ),
        );
      } else if (axios.isAxiosError(err) && err.response?.status === 403) {
        toast.error(
          t('ruleCatalog.denied', 'You are not authorized to remove this rule.'),
        );
      } else {
        toast.error(t('ruleCatalog.deleteError', 'Failed to remove rule.'));
      }
    } finally {
      setDeletingRule(false);
    }
  }

  const renderRuleList = (ruleList: ConfigurationRuleRead[]) => {
    if (ruleList.length === 0) {
      return <Text>{t('ruleCatalog.empty')}</Text>;
    }
    return (
      <Stack gap="sm">
        {ruleList.map((rule) => (
          <RuleCard
            key={rule.id}
            rule={fromConfigurationRule(rule, riskCharacteristics, deviceFamilies)}
            actions={
              <ActionIcon
                size="sm"
                variant="subtle"
                color="red"
                onClick={() => setRuleToDelete(rule)}
                aria-label={t('ruleCatalog.removeRule', 'Remove rule')}
              >
                <TrashIcon className="h-4 w-4" />
              </ActionIcon>
            }
          />
        ))}
      </Stack>
    );
  };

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
          <Switch
            label={t('ruleCatalog.includeRetired', 'Show retired rules')}
            checked={includeRetired}
            onChange={(e) => update('retired', e.currentTarget.checked ? 'true' : null)}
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
                {renderRuleList(safetyGateRules)}
              </Tabs.Panel>

              <Tabs.Panel value="INSPECTION_POINT" pt="md">
                {renderRuleList(inspectionPointRules)}
              </Tabs.Panel>

              <Tabs.Panel value="APPROVED_ACTION" pt="md">
                {renderRuleList(approvedActionRules)}
              </Tabs.Panel>
            </Tabs>
          ))}
        <Modal
          opened={ruleToDelete != null}
          onClose={() => setRuleToDelete(null)}
          title={t('ruleCatalog.deleteTitle', 'Remove Rule')}
          centered
        >
          <Stack gap="md">
            <Text size="sm">
              {ruleToDelete?.retired
                ? t(
                    'ruleCatalog.deleteRetiredConfirm',
                    'Are you sure you want to permanently remove retired rule "{{displayName}}" ({{ruleKey}})? If completely unused across all configurations, it will be deleted.',
                    {
                      displayName: ruleToDelete.displayName,
                      ruleKey: ruleToDelete.ruleKey,
                    },
                  )
                : t(
                    'ruleCatalog.deleteConfirm',
                    'Are you sure you want to remove rule "{{displayName}}" ({{ruleKey}})? If completely unused, it will be permanently deleted. If referenced by retired configurations, it will be marked as retired.',
                    {
                      displayName: ruleToDelete?.displayName,
                      ruleKey: ruleToDelete?.ruleKey,
                    },
                  )}
            </Text>
            <Group justify="flex-end" gap="sm">
              <Button
                variant="default"
                onClick={() => setRuleToDelete(null)}
                disabled={deletingRule}
              >
                {t('cancel', 'Cancel')}
              </Button>
              <Button
                color="red"
                loading={deletingRule}
                onClick={() => void handleDeleteRule()}
              >
                {t('delete', 'Delete')}
              </Button>
            </Group>
          </Stack>
        </Modal>
      </Stack>
    </Container>
  );
}
