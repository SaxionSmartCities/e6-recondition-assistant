import React from 'react';
import Button, { ButtonProps } from '../button/Button';
import './ConfirmModal.scss';
import { useTranslation } from 'react-i18next';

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

  if (!open) return null;

  const displayTitle = title ?? t('areYouSure');
  const displayConfirmLabel = confirmLabel ?? t('confirm');
  const displayCancelLabel = cancelLabel ?? t('cancel');
  const displayBusyText = busyText ?? t('busy');

  return (
    <div className="confirm-modal" onClick={onCancel}>
      <div className="confirm-modal__dialog" onClick={(e) => e.stopPropagation()} role="dialog" aria-modal="true">
        <h2 className="confirm-modal__title">{displayTitle}</h2>
        {message && <p className="confirm-modal__message">{message}</p>}

        <div className="confirm-modal__actions">
          <button type="button" className="confirm-modal__cancel" onClick={onCancel} disabled={busy}>
            {displayCancelLabel}
          </button>
          <Button variant={confirmVariant} onClick={onConfirm} disabled={busy}>
            {busy ? displayBusyText : displayConfirmLabel}
          </Button>
        </div>
      </div>
    </div>
  );
};

export default ConfirmModal;
