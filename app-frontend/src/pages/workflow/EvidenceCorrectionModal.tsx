import { useState } from 'react';
import { Button, Group, Modal, Stack, Text, Textarea } from '@mantine/core';
import { useTranslation } from 'react-i18next';
import type { WorkflowEvidenceHistoryItem } from '@api/model';
import { PhotoCapture, type Photo } from './PhotoCapture';
import { EvidenceThumbnail } from './EvidenceThumbnail';

export interface EvidenceCorrectionModalProps {
  opened: boolean;
  onClose: () => void;
  item: WorkflowEvidenceHistoryItem | null;
  busy?: boolean;
  disabled?: boolean;
  label?: string;
  onSubmit: (payload: {
    photo: Photo;
    reason: string;
    item: WorkflowEvidenceHistoryItem;
  }) => Promise<void> | void;
}

interface EvidenceCorrectionFormProps {
  item: WorkflowEvidenceHistoryItem;
  busy: boolean;
  disabled: boolean;
  label?: string;
  onClose: () => void;
  onSubmit: (payload: {
    photo: Photo;
    reason: string;
    item: WorkflowEvidenceHistoryItem;
  }) => Promise<void> | void;
}

function EvidenceCorrectionForm({
  item,
  busy,
  disabled,
  label,
  onClose,
  onSubmit,
}: EvidenceCorrectionFormProps) {
  const { t } = useTranslation();
  const [photos, setPhotos] = useState<Photo[]>([]);
  const [reason, setReason] = useState('');

  const handleSubmit = async () => {
    if (photos.length === 0 || !reason.trim()) return;
    await onSubmit({
      photo: photos[0],
      reason: reason.trim(),
      item,
    });
  };

  const contextLabel = label ?? t(`photo.context.${item.original.context}`);

  return (
    <Stack gap="md">
      <Group gap="md" align="center">
        <EvidenceThumbnail
          item={item.current}
          badgeText={t('evidenceHistory.current')}
          badgeColor="teal"
          label={contextLabel}
        />
        <Stack gap={4} style={{ flex: 1 }}>
          <Text size="sm" c="dimmed">
            {t('evidenceHistory.current')}:
          </Text>
          <Text size="sm" fw={500}>
            {contextLabel}
          </Text>
        </Stack>
      </Group>

      <PhotoCapture
        label={t('evidenceHistory.photo')}
        photos={photos}
        onChange={(value) => setPhotos(value.slice(-1))}
        disabled={disabled || busy}
      />

      <Textarea
        label={t('evidenceHistory.reason')}
        placeholder={t('evidenceHistory.reasonPlaceholder')}
        autosize
        minRows={2}
        disabled={disabled || busy}
        value={reason}
        onChange={(e) => setReason(e.currentTarget.value)}
      />

      <Group justify="flex-end" gap="sm">
        <Button
          type="button"
          variant="default"
          size="sm"
          onClick={onClose}
          disabled={busy}
        >
          {t('cancel')}
        </Button>
        <Button
          type="button"
          size="sm"
          color="brand"
          disabled={disabled || busy || photos.length === 0 || !reason.trim()}
          loading={busy}
          onClick={handleSubmit}
        >
          {t('evidenceHistory.submitCorrection')}
        </Button>
      </Group>
    </Stack>
  );
}

export function EvidenceCorrectionModal({
  opened,
  onClose,
  item,
  busy = false,
  disabled = false,
  label,
  onSubmit,
}: EvidenceCorrectionModalProps) {
  const { t } = useTranslation();
  const contextLabel = label ?? (item ? t(`photo.context.${item.original.context}`) : '');

  return (
    <Modal
      opened={opened && item !== null}
      onClose={onClose}
      size="md"
      centered
      title={
        <Text fw={600}>
          {t('evidenceHistory.correct')} — {contextLabel}
        </Text>
      }
    >
      {item && (
        <EvidenceCorrectionForm
          key={item.original.evidenceId}
          item={item}
          busy={busy}
          disabled={disabled}
          label={label}
          onClose={onClose}
          onSubmit={onSubmit}
        />
      )}
    </Modal>
  );
}
