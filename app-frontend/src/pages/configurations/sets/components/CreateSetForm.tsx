import { useState } from 'react';
import { Alert, Button, Group, Select, TextInput } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { ConfigurationSetRead } from '@api/model';
import { configurationSets } from '../../../../services/configurations.service';
import { useUnsavedChanges } from '../../hooks/useUnsavedChanges';

export interface CreateSetFormProps {
  view: 'types' | 'families';
  selected: string;
  selectedFamily: string;
  filteredSets?: ConfigurationSetRead[];
  admin: boolean;
  userOrganizationId?: number;
  onCreated: () => Promise<unknown> | void;
}

export function CreateSetForm({
  view,
  selected,
  selectedFamily,
  filteredSets,
  admin,
  userOrganizationId,
  onCreated,
}: CreateSetFormProps) {
  const { t } = useTranslation();
  const [name, setName] = useState('');
  const [scope, setScope] = useState('GLOBAL');
  const [organization, setOrganization] = useState('');
  const [saving, setSaving] = useState(false);
  useUnsavedChanges(!!name.trim());

  const orgId = admin ? Number(organization) : userOrganizationId;
  const organizationScope = !admin || scope === 'ORGANIZATION';
  const familySetExists =
    view === 'families' &&
    Boolean(selectedFamily) &&
    ((organizationScope &&
      Boolean(orgId) &&
      filteredSets?.some((s) => s.scopeType === 'ORGANIZATION' && s.organizationId === orgId)) ||
      (!organizationScope && filteredSets?.some((s) => s.scopeType === 'GLOBAL')));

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
      await onCreated();
    } finally {
      setSaving(false);
    }
  }

  if (!admin && userOrganizationId == null) {
    return null;
  }

  return (
    <>
      {familySetExists && <Alert color="yellow">{t('configuration.familySetExists')}</Alert>}
      <Group align="end">
        {admin && (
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
            admin && scope === 'GLOBAL'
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
            (admin &&
              scope === 'ORGANIZATION' &&
              (!Number.isInteger(Number(organization)) || Number(organization) <= 0))
          }
          loading={saving}
          onClick={() => void create()}
        >
          {t('configuration.create')}
        </Button>
      </Group>
    </>
  );
}
