import { useTranslation } from 'react-i18next';
import { Button, Group, Paper, Stack, Text } from '@mantine/core';
import type { PendingJob } from '../workflowStorage';
import tone from '../tone.module.css';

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
    <Paper role="status" withBorder p="md" mb="md" className={tone.panel} mod={{ tone: 'warning' }}>
      <Stack gap="xs">
        <Text fw={500}>{t(messageKey)}</Text>
        <Group gap="sm">
          {pendingJob !== 'unrecoverable' && !pendingJob.actionStarted && (
            <Button
              type="button"
              color="brand"
              size="sm"
              mih={44}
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
              mih={44}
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
                mih={44}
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
                  mih={44}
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
    </Paper>
  );
}

export default PendingUploadRecoveryBanner;
