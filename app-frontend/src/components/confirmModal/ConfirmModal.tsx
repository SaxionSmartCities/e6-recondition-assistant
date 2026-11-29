import React from 'react';
import Button, { ButtonProps } from '../button/Button';
import { useTranslation } from 'react-i18next';
import { Modal, Text, Group } from '@mantine/core';

export interface ConfirmModalProps {
  open: boolean;
  title?: string;
  message?: string;
  confirmLabel?: string;
  cancelLabel?: string;
  confirmVariant?: ButtonProps['variant'];
  onConfirm: () => void | Promise<void>;
  onCancel: () => void;
  busy?: boolean;
  busyText?: string;
}

/**
 * Generic confirm pop-up. Used for destructive actions or user confirmations.
 * Renders nothing when `open` is false.
 */
const ConfirmModal: React.FC<ConfirmModalProps> = ({
  open,
  title,
  message,
  confirmLabel,
  cancelLabel,
  confirmVariant = 'danger',
  onConfirm,
  onCancel,
  busy = false,
  busyText,
}) => {
  const { t } = useTranslation();

  const displayTitle = title ?? t('areYouSure');
  const displayConfirmLabel = confirmLabel ?? t('confirm');
  const displayCancelLabel = cancelLabel ?? t('cancel');
  const displayBusyText = busyText ?? t('busy');

  return (
    <Modal
      opened={open}
      onClose={onCancel}
      title={<Text fw={700} size="lg" c="slate.9">{displayTitle}</Text>}
      centered
      radius="md"
      padding="lg"
      withCloseButton={!busy}
    >
      {message && (
        <Text size="sm" c="slate.6" mb="lg" className="leading-relaxed">
          {message}
        </Text>
      )}

      <Group justify="flex-end" gap="sm" mt="md">
        <button
          type="button"
          className="h-10 px-5 border border-slate-200 rounded-md bg-white text-slate-900 text-[15px] font-bold cursor-pointer hover:bg-slate-50 disabled:opacity-60 disabled:cursor-not-allowed transition-colors duration-200"
          onClick={onCancel}
          disabled={busy}
        >
          {displayCancelLabel}
        </button>
        <Button variant={confirmVariant} onClick={onConfirm} disabled={busy}>
          {busy ? displayBusyText : displayConfirmLabel}
        </Button>
      </Group>
    </Modal>
  );
};

export default ConfirmModal;
