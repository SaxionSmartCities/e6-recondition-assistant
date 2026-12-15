import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Alert,
  Button,
  Checkbox,
  Collapse,
  Group,
  Modal,
  SegmentedControl,
  Select,
  Stack,
  Text,
  TextInput,
} from '@mantine/core';
import { useTranslation } from 'react-i18next';
import { toast } from 'react-toastify';
import type { ConfigurationSetRead, DeviceFamily, DeviceType } from '@api/model';
import { configurationSets } from '../../services/configurations.service';
import { deviceTypesService } from '../../services/device-types.service';
import { deviceFamiliesService } from '../../services/device-families.service';
import { useCapabilities } from './configurationShared';

export interface NewConfigurationModalProps {
  opened: boolean;
  onClose: () => void;
  onSuccess?: (setId: number, versionId?: number) => void;
  initialTargetType?: 'types' | 'families';
  initialTargetId?: number;
  existingSets?: ConfigurationSetRead[];
}

export function NewConfigurationModal({
  opened,
  onClose,
  onSuccess,
  initialTargetType = 'types',
  initialTargetId,
  existingSets,
}: NewConfigurationModalProps) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const capabilities = useCapabilities();

  const [targetType, setTargetType] = useState<'types' | 'families'>(initialTargetType);
  const [selectedDeviceTypeId, setSelectedDeviceTypeId] = useState<string | null>(
    initialTargetType === 'types' && initialTargetId ? String(initialTargetId) : null,
  );
  const [selectedDeviceFamilyId, setSelectedDeviceFamilyId] = useState<string | null>(
    initialTargetType === 'families' && initialTargetId ? String(initialTargetId) : null,
  );
  const [scope, setScope] = useState<'GLOBAL' | 'ORGANIZATION'>('GLOBAL');
  const [organization, setOrganization] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [autoCreateDraft, setAutoCreateDraft] = useState(true);
  const [showInstructions, setShowInstructions] = useState(false);
  const [instructions, setInstructions] = useState<Record<string, string>>({
    ON_HOLD: '',
    ESCALATED: '',
    IN_REPAIR: '',
    COMPLETED: '',
    SCRAPPED: '',
  });

  const [deviceTypes, setDeviceTypes] = useState<DeviceType[]>([]);
  const [deviceFamilies, setDeviceFamilies] = useState<DeviceFamily[]>([]);
  const [allSets, setAllSets] = useState<ConfigurationSetRead[]>(existingSets ?? []);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Sync initial target if modal opens or initial values change
  useEffect(() => {
    if (opened) {
      setTargetType(initialTargetType);
      if (initialTargetType === 'types' && initialTargetId) {
        setSelectedDeviceTypeId(String(initialTargetId));
      }
      if (initialTargetType === 'families' && initialTargetId) {
        setSelectedDeviceFamilyId(String(initialTargetId));
      }
      setError(null);
    }
  }, [opened, initialTargetType, initialTargetId]);

  // Load types, families and sets if not present
  useEffect(() => {
    if (!opened) return;
    let active = true;

    async function loadData() {
      try {
        const [typesData, familiesData, setsData] = await Promise.all([
          deviceTypesService.searchDeviceTypes('', undefined),
          deviceFamiliesService.searchDeviceFamilies(),
          existingSets ? Promise.resolve({ data: existingSets }) : configurationSets.listConfigurationSets(),
        ]);
        if (!active) return;
        setDeviceTypes(typesData ?? []);
        setDeviceFamilies(familiesData ?? []);
        if (setsData?.data) {
          setAllSets(setsData.data);
        }
      } catch (err) {
        if (active) {
          setError(t('configuration.network', 'Request failed. Check your connection and retry.'));
        }
      }
    }

    void loadData();
    return () => {
      active = false;
    };
  }, [opened, existingSets, t]);

  const orgId = capabilities.admin ? Number(organization) : capabilities.organizationId;
  const isOrganizationScope = !capabilities.admin || scope === 'ORGANIZATION';

  // Auto-generate a suggested name when target changes if user hasn't typed their own
  const handleDeviceTypeChange = useCallback(
    (val: string | null) => {
      setSelectedDeviceTypeId(val);
      if (val && !displayName) {
        const matched = deviceTypes.find((d) => String(d.id) === val);
        if (matched?.displayName) {
          const suffix = isOrganizationScope ? 'Org' : 'Global';
          setDisplayName(`${matched.displayName} - ${suffix}`);
        }
      }
    },
    [deviceTypes, displayName, isOrganizationScope],
  );

  const handleDeviceFamilyChange = useCallback(
    (val: string | null) => {
      setSelectedDeviceFamilyId(val);
      if (val && !displayName) {
        const matched = deviceFamilies.find((f) => String(f.id) === val);
        if (matched?.displayName) {
          const suffix = isOrganizationScope ? 'Org' : 'Global';
          setDisplayName(`${matched.displayName} - ${suffix}`);
        }
      }
    },
    [deviceFamilies, displayName, isOrganizationScope],
  );

  // Check if family set exists
  const familySetExists =
    targetType === 'families' &&
    Boolean(selectedDeviceFamilyId) &&
    allSets.some(
      (s) =>
        s.deviceFamilyId === Number(selectedDeviceFamilyId) &&
        ((isOrganizationScope &&
          Boolean(orgId) &&
          s.scopeType === 'ORGANIZATION' &&
          s.organizationId === orgId) ||
          (!isOrganizationScope && s.scopeType === 'GLOBAL')),
    );

  const canSubmit =
    Boolean(displayName.trim()) &&
    !saving &&
    !familySetExists &&
    (targetType === 'types' ? Boolean(selectedDeviceTypeId) : Boolean(selectedDeviceFamilyId)) &&
    (!isOrganizationScope || (Boolean(orgId) && Number.isInteger(orgId) && orgId! > 0));

  async function handleSubmit() {
    if (!canSubmit) return;
    setSaving(true);
    setError(null);

    try {
      const payload = {
        displayName: displayName.trim(),
        scopeType: isOrganizationScope ? ('ORGANIZATION' as const) : ('GLOBAL' as const),
        ...(isOrganizationScope && orgId ? { organizationId: orgId } : {}),
        ...(targetType === 'types'
          ? { deviceTypeId: Number(selectedDeviceTypeId) }
          : { deviceFamilyId: Number(selectedDeviceFamilyId) }),
      };

      const setResponse = await configurationSets.createConfigurationSet(payload);
      const newSetId = setResponse.data.id;

      let newVersionId: number | undefined;
      if (autoCreateDraft) {
        const activeInstructions = Object.fromEntries(
          Object.entries(instructions).filter(([_, v]) => v.trim()),
        );
        const draftResponse = await configurationSets.createDraftVersion(
          newSetId,
          Object.keys(activeInstructions).length > 0
            ? { statusInstructions: activeInstructions }
            : {},
        );
        newVersionId = draftResponse.data.id;
      }

      toast.success(
        autoCreateDraft
          ? t('configuration.draftCreated', 'Draft version created successfully.')
          : t('configuration.configurationCreated', 'Configuration set created successfully.'),
      );

      onSuccess?.(newSetId, newVersionId);
      onClose();

      if (newVersionId) {
        navigate(`/configurations/versions/${newVersionId}/edit`);
      } else {
        navigate(`/configurations/sets/${newSetId}`);
      }
    } catch (err: unknown) {
      setError(t('configuration.validation', 'Invalid values. Check the form and retry.'));
    } finally {
      setSaving(false);
    }
  }

  const typeOptions = deviceTypes
    .filter((d) => d.id != null)
    .map((d) => ({
      value: String(d.id),
      label: d.displayName ? `${d.displayName} (#${d.id})` : `#${d.id}`,
    }));

  const familyOptions = deviceFamilies
    .filter((f) => f.id != null)
    .map((f) => ({
      value: String(f.id),
      label: f.displayName ? `${f.displayName} (#${f.id})` : `#${f.id}`,
    }));

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      title={t('configuration.newConfiguration', 'New configuration')}
      size="lg"
    >
      <Stack gap="md">
        {error ? (
          <Alert color="red" role="alert">
            {error}
          </Alert>
        ) : null}

        <SegmentedControl
          value={targetType}
          onChange={(val) => setTargetType(val as 'types' | 'families')}
          data={[
            { label: t('configuration.deviceType', 'Device type'), value: 'types' },
            { label: t('configuration.deviceFamily', 'Device family'), value: 'families' },
          ]}
        />

        {targetType === 'types' ? (
          <Select
            label={t('configuration.deviceType', 'Device type')}
            placeholder={t('configuration.selectDevice', 'Select a device type')}
            searchable
            clearable
            data={typeOptions}
            value={selectedDeviceTypeId}
            onChange={handleDeviceTypeChange}
            required
          />
        ) : (
          <Select
            label={t('configuration.deviceFamily', 'Device family')}
            placeholder={t('configuration.selectFamily', 'Select a device family')}
            searchable
            clearable
            data={familyOptions}
            value={selectedDeviceFamilyId}
            onChange={handleDeviceFamilyChange}
            required
          />
        )}

        {familySetExists ? (
          <Alert color="yellow">{t('configuration.familySetExists')}</Alert>
        ) : null}

        {capabilities.admin ? (
          <Group grow align="flex-start">
            <Select
              label={t('configuration.scope', 'Scope')}
              value={scope}
              onChange={(v) => setScope((v as 'GLOBAL' | 'ORGANIZATION') ?? 'GLOBAL')}
              data={[
                { label: t('configuration.globalScope', 'Global'), value: 'GLOBAL' },
                { label: t('configuration.organizationScope', 'Organization'), value: 'ORGANIZATION' },
              ]}
            />
            {scope === 'ORGANIZATION' ? (
              <TextInput
                type="number"
                label={t('configuration.organization', 'Organization ID')}
                value={organization}
                onChange={(e) => setOrganization(e.currentTarget.value)}
                required
              />
            ) : null}
          </Group>
        ) : (
          <TextInput
            label={t('configuration.scope', 'Scope')}
            value={`${t('configuration.organizationScope', 'Organization')} (${capabilities.organizationId ?? ''})`}
            disabled
          />
        )}

        <TextInput
          label={t('configuration.name', 'Configuration name')}
          placeholder="e.g. Hoover X1 Vacuum - Global"
          value={displayName}
          onChange={(e) => setDisplayName(e.currentTarget.value)}
          required
        />

        <Checkbox
          label={t('configuration.autoCreateDraft', 'Automatically create initial Draft Version #1')}
          checked={autoCreateDraft}
          onChange={(e) => setAutoCreateDraft(e.currentTarget.checked)}
        />

        {autoCreateDraft ? (
          <Stack gap="xs">
            <Button
              variant="subtle"
              size="xs"
              onClick={() => setShowInstructions((prev) => !prev)}
            >
              {t('configuration.statusInstructions', 'Status instructions')} {showInstructions ? '▲' : '▼'}
            </Button>
            <Collapse in={showInstructions}>
              <Stack
                gap="xs"
                p="xs"
                style={{
                  border: '1px solid var(--mantine-color-default-border)',
                  borderRadius: 'var(--mantine-radius-sm)',
                }}
              >
                <Text size="sm" fw={600}>
                  {t('configuration.statusInstructions', 'Status instructions')}
                </Text>
                {['ON_HOLD', 'ESCALATED', 'IN_REPAIR', 'COMPLETED', 'SCRAPPED'].map((st) => (
                  <TextInput
                    key={st}
                    size="xs"
                    label={t('configuration.statusInstruction', { status: st })}
                    value={instructions[st] ?? ''}
                    onChange={(e) =>
                      setInstructions({ ...instructions, [st]: e.currentTarget.value })
                    }
                  />
                ))}
              </Stack>
            </Collapse>
          </Stack>
        ) : null}

        <Group justify="flex-end" mt="md">
          <Button variant="default" onClick={onClose} disabled={saving}>
            {t('common.cancel', 'Cancel')}
          </Button>
          <Button loading={saving} disabled={!canSubmit} onClick={() => void handleSubmit()}>
            {t('configuration.create', 'Create')}
          </Button>
        </Group>
      </Stack>
    </Modal>
  );
}
