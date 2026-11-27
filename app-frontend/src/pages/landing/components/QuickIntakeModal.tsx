import React, { useEffect, useState } from 'react';
import {
  Modal,
  TextInput,
  Select,
  Button,
  Group,
  Stack,
  Text,
  Alert,
} from '@mantine/core';
import {
  QrCodeIcon,
  ExclamationCircleIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { IntakeJobRequest } from '../../../models/landing';
import type { DeviceType, OrganizationSummary } from '@api/model';

export interface QuickIntakeModalProps {
  opened: boolean;
  onClose: () => void;
  onSubmit: (request: IntakeJobRequest) => Promise<void> | void;
  searchDeviceTypes: (search: string) => Promise<DeviceType[]>;
  administrator?: boolean;
  loadOrganizations?: () => Promise<OrganizationSummary[]>;
  loading?: boolean;
}

export const QuickIntakeModal: React.FC<QuickIntakeModalProps> = ({
  opened,
  onClose,
  onSubmit,
  searchDeviceTypes,
  administrator = false,
  loadOrganizations,
  loading = false,
}) => {
  const { t } = useTranslation();

  const [deviceId, setDeviceId] = useState('');
  const [deviceTypeId, setDeviceTypeId] = useState<string | null>(null);
  const [search, setSearch] = useState('');
  const [deviceTypes, setDeviceTypes] = useState<DeviceType[]>([]);
  const [searchError, setSearchError] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [organizationId, setOrganizationId] = useState<string | null>(null);
  const [organizations, setOrganizations] = useState<OrganizationSummary[]>([]);
  const [organizationError, setOrganizationError] = useState(false);

  useEffect(() => {
    if (!opened || !administrator || !loadOrganizations) return;
    let active = true;
    setOrganizations([]);
    setOrganizationError(false);
    loadOrganizations().then((items) => { if (active) setOrganizations(items); })
      .catch(() => { if (active) setOrganizationError(true); });
    return () => { active = false; };
  }, [opened, administrator, loadOrganizations]);

  const resetState = () => {
    setDeviceId('');
    setDeviceTypeId(null);
    setOrganizationId(null);
    setSearch('');
    setDeviceTypes([]);
    setSearchError(null);
    setError(null);
    setSubmitting(false);
  };

  const handleClose = () => {
    resetState();
    onClose();
  };


  const handleSubmit = async (e: React.SubmitEvent) => {
    e.preventDefault();
    setError(null);

    if (!deviceId.trim()) {
      setError(t('landing.intake.requiredField', 'Device Serial Number / Barcode is required'));
      return;
    }

    if (!deviceTypeId || !deviceTypes.some((type) => String(type.id) === deviceTypeId)) {
      setError('Select a device type from the search results');
      return;
    }

    if (administrator && !organizations.some((org) => String(org.id) === organizationId)) {
      setError('Select an organization');
      return;
    }

    try {
      setSubmitting(true);
      await onSubmit({
        deviceIdentifier: deviceId.trim(),
        deviceTypeId: Number(deviceTypeId),
        ...(administrator ? { organizationId: Number(organizationId) } : {}),
      });
      resetState();
      onClose();
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : 'Failed to create intake job. Please try again.';
      setError(message);
    } finally {
      setSubmitting(false);
    }
  };

  const handleSearch = async () => {
    setDeviceTypeId(null);
    setSearchError(null);
    try {
      setDeviceTypes(await searchDeviceTypes(search.trim()));
    } catch {
      setDeviceTypes([]);
      setSearchError('Device type search is unavailable. Try again when connected.');
    }
  };

  const selectData = deviceTypes.filter((type) => Number.isSafeInteger(type.id)).map((type) => ({
    value: String(type.id),
    label: type.displayName || `Device type ${type.id}`,
  }));

  return (
    <Modal
      opened={opened}
      onClose={handleClose}
      title={
        <Group gap="xs">
          <QrCodeIcon className="w-5 h-5 text-brand-600 dark:text-brand-400" />
          <Text fw={700} size="lg">
            {t('landing.intake.title', 'Quick Device Intake')}
          </Text>
        </Group>
      }
      radius="md"
      size="lg"
      centered
    >
      <form onSubmit={handleSubmit}>
        <Stack gap="md">
          {error && (
            <Alert
              icon={<ExclamationCircleIcon className="w-5 h-5" />}
              color="danger"
              radius="md"
              title="Validation Error"
            >
              {error}
            </Alert>
          )}

          {administrator && <>
            {organizationError && <Alert color="danger">Organizations are unavailable. Close and reopen to retry.</Alert>}
            <Select label="Organization" placeholder="Select organization..." required searchable
              data={organizations.filter((org) => Number.isSafeInteger(org.id)).map((org) => ({ value: String(org.id), label: org.displayName }))}
              value={organizationId} onChange={setOrganizationId} />
          </>}

          <TextInput
            label={t('landing.intake.barcodeLabel', 'Device Serial Number / Barcode')}
            placeholder={t(
              'landing.intake.barcodePlaceholder',
              'Scan barcode or type serial number (e.g. DEV-VAC-9021)...',
            )}
            description={t(
              'landing.intake.barcodeHelp',
              'Focus here and scan using your barcode scanner or keyboard',
            )}
            value={deviceId}
            onChange={(e) => setDeviceId(e.currentTarget.value)}
            required
            autoFocus
            radius="md"
            leftSection={<QrCodeIcon className="w-5 h-5 text-slate-400" />}
          />

          <TextInput label="Search device types" value={search} onChange={(e) => setSearch(e.currentTarget.value)} />
          <Button type="button" variant="default" onClick={handleSearch}>Search</Button>
          {searchError && <Alert color="danger">{searchError}</Alert>}
          <Select
            label="Device type"
            placeholder="Select device type..."
            data={selectData}
            value={deviceTypeId}
            onChange={setDeviceTypeId}
            searchable
            clearable
            required
            radius="md"
          />


          <Group justify="flex-end" gap="sm" mt="md">
            <Button variant="default" radius="md" onClick={handleClose} disabled={submitting || loading}>
              {t('cancel', 'Cancel')}
            </Button>
            <Button
              type="submit"
              color="brand"
              radius="md"
              loading={submitting || loading}
            >
              {t('landing.intake.startWorkflow', 'Start Guided Workflow')}
            </Button>
          </Group>
        </Stack>
      </form>
    </Modal>
  );
};

export default QuickIntakeModal;
