import React, { useState } from 'react';
import { Alert, Badge, Button, Group, Modal, Paper, Radio, Stack, Text, Textarea } from '@mantine/core';
import {
  ArrowTopRightOnSquareIcon,
  ExclamationCircleIcon,
  ShieldExclamationIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import axios from 'axios';
import type { WorkflowDashboardJob, WorkflowReviewRequest } from '@api/model';
import { familyLabel, formatDateTime, sectionLabel } from '../dashboard-job';

type ReviewDecision = WorkflowReviewRequest['decision'];

const DECISIONS: { value: ReviewDecision; color: string }[] = [
  { value: 'RESUME', color: 'brand' },
  { value: 'REPAIR', color: 'brand' },
  { value: 'SCRAP_DEVICE', color: 'danger' },
  { value: 'TERMINATE', color: 'danger' },
];

const FINAL_DECISIONS: ReadonlySet<ReviewDecision> = new Set(['SCRAP_DEVICE', 'TERMINATE']);

export interface EscalationQuickActionModalProps {
  opened: boolean;
  item: WorkflowDashboardJob | null;
  onClose: () => void;
  onSubmit: (jobId: number, request: WorkflowReviewRequest) => Promise<void> | void;
  onOpenJob?: (item: WorkflowDashboardJob) => void;
  canResolve?: boolean;
}

export const EscalationQuickActionModal: React.FC<EscalationQuickActionModalProps> = ({
  opened,
  item,
  onClose,
  onSubmit,
  onOpenJob,
  canResolve = false,
}) => {
  const { t } = useTranslation();

  const [decision, setDecision] = useState<ReviewDecision>('RESUME');
  const [justification, setJustification] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const resetState = () => {
    setDecision('RESUME');
    setJustification('');
    setError(null);
    setSubmitting(false);
  };

  const handleClose = () => {
    resetState();
    onClose();
  };

  if (!item) return null;

  const escalation = item.escalation;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!canResolve || submitting) return;

    const text = justification.trim();
    if (!text) {
      setError(
        t(
          'landing.escalationModal.justificationMissing',
          'A written justification is mandatory for audit and compliance.',
        ),
      );
      return;
    }

    try {
      setSubmitting(true);
      await onSubmit(item.jobId, { revision: item.revision, decision, justification: text });
      resetState();
      onClose();
    } catch (err: unknown) {
      const status = axios.isAxiosError(err) ? err.response?.status : undefined;
      const key =
        status === 401
          ? 'sessionExpired'
          : status === 403
            ? 'forbidden'
            : status === 404
              ? 'notFound'
              : status === 400 || status === 409
                ? 'rejected'
                : 'unconfirmed';
      setError(t(`landing.escalationModal.errors.${key}`));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      opened={opened}
      onClose={handleClose}
      title={
        <Group gap="xs">
          <ShieldExclamationIcon width={20} height={20} style={{ color: 'var(--mantine-color-danger-text)' }} />
          <Text fw={700} size="lg">
            {t('landing.escalationModal.title', 'Escalation Review')}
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
              icon={<ExclamationCircleIcon width={20} height={20} />}
              color="danger"
              radius="md"
              title={t('landing.escalationModal.notApplied', 'Resolution not applied')}
            >
              {error}
            </Alert>
          )}

          <Paper withBorder p="sm" radius="md" bg="var(--mantine-color-default-hover)">
            <Group justify="space-between" align="center" mb="xs">
              <Text size="sm" fw={700} ff="monospace">
                {item.jobId}
              </Text>
              <Badge color="danger" variant="light" size="sm">
                {escalation
                  ? t(`landing.queues.cause.${escalation.cause}`, escalation.cause)
                  : t('landing.escalationModal.causeUnavailable', 'Cause unavailable')}
              </Badge>
            </Group>
            <Group gap="md">
              <Text size="xs" c="dimmed">
                {t('landing.escalationModal.device', 'Device')}:{' '}
                <Text span fw={600} c="bright">{item.deviceIdentifier}</Text>
              </Text>
              <Text size="xs" c="dimmed">
                {t('landing.queues.category', 'UNU Category')}:{' '}
                <Text span fw={600} c="bright">{familyLabel(item.deviceFamilyId)}</Text>
              </Text>
              <Text size="xs" c="dimmed">
                {t('landing.queues.operator', 'Operator')}:{' '}
                <Text span fw={600} c="bright">{item.operatorDisplayName || '—'}</Text>
              </Text>
            </Group>
          </Paper>

          <Paper
            withBorder
            p="sm"
            radius="md"
            bg="var(--mantine-color-danger-light)"
            style={{ borderColor: 'var(--mantine-color-danger-3)' }}
          >
            <Text size="xs" fw={700} c="danger.7" tt="uppercase" mb={4}>
              {t('landing.escalationModal.failureReason', 'Escalation reason')}
            </Text>
            <Text size="sm" fw={600} c="bright">
              {escalation?.ruleDisplayName || escalation?.ruleId || sectionLabel(item)}
            </Text>
            {escalation?.ruleId && (
              <Text size="xs" c="dimmed" mt={4} ff="monospace">
                {t('landing.escalationModal.ruleId', 'Rule ID')}: {escalation.ruleId}
              </Text>
            )}
            <Text size="xs" c="dimmed" mt={4}>
              {t('landing.queues.section', 'Current Section')}: {sectionLabel(item)}
            </Text>
            <Text size="xs" c="dimmed" mt={4}>
              {t('landing.queues.escalatedAt', 'Escalated at')}: {formatDateTime(escalation?.escalatedAt)}
            </Text>
          </Paper>

          {!canResolve && (
            <Alert color="blue">
              {t(
                'landing.escalationModal.notAllowed',
                'Only a technician, supervisor or administrator can resolve this escalation.',
              )}
            </Alert>
          )}
          {canResolve && (
            <>
              <Radio.Group
                value={decision}
                onChange={(value) => setDecision(value as ReviewDecision)}
                label={t('landing.escalationModal.decisionLabel', 'Review decision')}
                required
              >
                <Stack gap="xs" mt="xs">
                  {DECISIONS.map(({ value, color }) => (
                    <Radio
                      key={value}
                      value={value}
                      color={color}
                      label={t(`landing.escalationModal.decisions.${value}`, value)}
                    />
                  ))}
                </Stack>
              </Radio.Group>

              {FINAL_DECISIONS.has(decision) && (
                <Alert color="yellow">
                  {t(
                    'landing.escalationModal.finalEvidenceNote',
                    'Final photos are added on the job page. If the configuration requires them, the job waits for evidence after this decision.',
                  )}
                </Alert>
              )}

              <Textarea
                label={t('landing.escalationModal.justificationLabel', 'Justification')}
                placeholder={t(
                  'landing.escalationModal.justificationPlaceholder',
                  'Enter the reason or findings for this review decision',
                )}
                description={t(
                  'landing.escalationModal.justificationRequired',
                  'A written justification is mandatory for audit and compliance.',
                )}
                value={justification}
                onChange={(e) => setJustification(e.currentTarget.value)}
                maxLength={4096}
                required
                rows={3}
                radius="md"
              />
            </>
          )}

          <Group justify="space-between" gap="sm" mt="md">
            {onOpenJob ? (
              <Button
                variant="subtle"
                radius="md"
                rightSection={<ArrowTopRightOnSquareIcon width={14} height={14} />}
                onClick={() => onOpenJob(item)}
                disabled={submitting}
              >
                {t('landing.escalationModal.openJob', 'Open job')}
              </Button>
            ) : (
              <span />
            )}
            <Group gap="sm">
              <Button variant="default" radius="md" onClick={handleClose} disabled={submitting}>
                {t('cancel', 'Cancel')}
              </Button>
              {canResolve && (
                <Button
                  type="submit"
                  color={FINAL_DECISIONS.has(decision) ? 'danger' : 'brand'}
                  radius="md"
                  loading={submitting}
                >
                  {t('landing.escalationModal.submit', 'Apply review decision')}
                </Button>
              )}
            </Group>
          </Group>
        </Stack>
      </form>
    </Modal>
  );
};

export default EscalationQuickActionModal;
