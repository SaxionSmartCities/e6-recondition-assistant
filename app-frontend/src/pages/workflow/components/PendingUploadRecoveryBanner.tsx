import { useTranslation } from 'react-i18next';
import { Group, Stack, Text } from '@mantine/core';
import { Button } from './WorkflowButton';
import type { PendingJob } from '../workflowStorage';

export interface PendingUploadRecoveryBannerProps {
  pendingJob: PendingJob | 'unrecoverable' | null;
  investigatedPending: string | null;
  busy: boolean;
  onRetry: () => void;
  onRecover: (mode: 'abandon' | 'investigate' | 'acknowledge') => void;
}

export function PendingUploadRecoveryBanner({
  pendingJob,
  investigatedPending,
  busy,
  onRetry,
  onRecover,
}: PendingUploadRecoveryBannerProps) {
  const { t } = useTranslation();

  if (!pendingJob) return null;

  const messageKey =
    pendingJob === 'unrecoverable'
      ? 'photo.uploadUnreadable'
      : pendingJob.actionRejected
        ? 'photo.actionRejected'
        : pendingJob.actionStarted
          ? 'photo.actionUncertain'
          : 'photo.uploadPending';

  return (
    <div role="status" className="p-4 rounded-md bg-amber-50 border border-amber-300 text-amber-900 mb-4">
      <Stack gap="xs">
        <Text fw={500}>{t(messageKey)}</Text>
        <Group gap="sm">
          {pendingJob !== 'unrecoverable' && !pendingJob.actionStarted && (
            <Button
              type="button"
              color="brand"
              size="sm"
              className="min-h-[44px]"
              disabled={busy}
              onClick={onRetry}
            >
              {t('photo.retryUpload')}
            </Button>
          )}
          {pendingJob !== 'unrecoverable' && (!pendingJob.actionStarted || pendingJob.actionRejected) && (
            <Button
              type="button"
              color="danger"
              variant="light"
              size="sm"
              className="min-h-[44px]"
              disabled={busy}
              onClick={() => onRecover('abandon')}
            >
              {t('photo.abandon')}
            </Button>
          )}
          {pendingJob !== 'unrecoverable' && pendingJob.actionStarted && !pendingJob.actionRejected && (
            <>
              <Button
                type="button"
                color="brand"
                size="sm"
                className="min-h-[44px]"
                disabled={busy}
                onClick={() => onRecover('investigate')}
              >
                {t('photo.investigate')}
              </Button>
              {investigatedPending && (
                <Button
                  type="button"
                  variant="outline"
                  color="brand"
                  size="sm"
                  className="min-h-[44px]"
                  disabled={busy}
                  onClick={() => onRecover('acknowledge')}
                >
                  {t('photo.acknowledge')}
                </Button>
              )}
            </>
          )}
        </Group>
      </Stack>
    </div>
  );
}

export default PendingUploadRecoveryBanner;
