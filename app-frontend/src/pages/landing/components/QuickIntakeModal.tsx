import React, { useState } from 'react';
import {
  Modal,
  TextInput,
  Select,
  Textarea,
  Button,
  Group,
  Stack,
  Text,
  Badge,
  Alert,
} from '@mantine/core';
import {
  QrCodeIcon,
  InformationCircleIcon,
  ExclamationCircleIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { UNUCategoryOption, IntakeJobRequest } from '../../../models/landing';
import { UNU_CATEGORIES_PRESETS } from '../../../models/landing';

export interface QuickIntakeModalProps {
  opened: boolean;
  onClose: () => void;
  onSubmit: (request: IntakeJobRequest) => Promise<void> | void;
  categories?: UNUCategoryOption[];
  loading?: boolean;
}

export const QuickIntakeModal: React.FC<QuickIntakeModalProps> = ({
  opened,
  onClose,
  onSubmit,
  categories = UNU_CATEGORIES_PRESETS,
  loading = false,
}) => {
  const { t } = useTranslation();

  const [deviceId, setDeviceId] = useState('');
  const [unuCategory, setUnuCategory] = useState<string | null>(null);
  const [notes, setNotes] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const resetState = () => {
    setDeviceId('');
    setUnuCategory(null);
    setNotes('');
    setError(null);
    setSubmitting(false);
  };

  const handleClose = () => {
    resetState();
    onClose();
  };

  const selectedCategoryOption = categories.find((c) => c.code === unuCategory);

  const handleSubmit = async (e: React.SubmitEvent) => {
    e.preventDefault();
    setError(null);

    if (!deviceId.trim()) {
      setError(t('landing.intake.requiredField', 'Device Serial Number / Barcode is required'));
      return;
    }

    if (!unuCategory) {
      setError(t('landing.intake.requiredField', 'UNU Appliance Category is required'));
      return;
    }

    try {
      setSubmitting(true);
      await onSubmit({
        deviceId: deviceId.trim(),
        unuCategory,
        notes: notes.trim() || undefined,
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

  const selectData = categories.map((c) => ({
    value: c.code,
    label: `${c.code} - ${c.name} (${c.group})`,
  }));

  const riskBadgeColor: Record<string, string> = {
    LOW: 'secondary',
    MEDIUM: 'warning',
    HIGH: 'danger',
  };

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

          <Select
            label={t('landing.intake.categoryLabel', 'UNU Key / Appliance Category')}
            placeholder={t('landing.intake.categoryPlaceholder', 'Select UNU category...')}
            data={selectData}
            value={unuCategory}
            onChange={setUnuCategory}
            searchable
            clearable
            required
            radius="md"
          />

          {selectedCategoryOption && (
            <Group gap="xs" align="center" className="p-2.5 rounded-md bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700">
              <InformationCircleIcon className="w-4 h-4 text-brand-600" />
              <Text size="xs" c="dimmed">
                Category Risk Profile:
              </Text>
              <Badge
                size="sm"
                variant="filled"
                color={riskBadgeColor[selectedCategoryOption.riskLevel] || 'gray'}
              >
                {selectedCategoryOption.riskLevel} Risk
              </Badge>
              <Text size="xs" c="dimmed">
                • Group: {selectedCategoryOption.group}
              </Text>
            </Group>
          )}

          <Textarea
            label={t('landing.intake.notesLabel', 'Intake Notes (Optional)')}
            placeholder={t(
              'landing.intake.notesPlaceholder',
              'Visible defects, missing accessories, customer comments...',
            )}
            value={notes}
            onChange={(e) => setNotes(e.currentTarget.value)}
            rows={3}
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
