import React, { useState } from 'react';
import {
  Modal,
  Radio,
  Textarea,
  Button,
  Group,
  Stack,
  Text,
  Badge,
  Paper,
  Alert,
} from '@mantine/core';
import {
  ShieldExclamationIcon,
  ExclamationCircleIcon,
} from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import type { EscalationResolutionRequest } from '../../../models/landing';
import { EscalationDecision, EscalationQueueItem } from '@api/model';

export interface EscalationQuickActionModalProps {
  opened: boolean;
  item: EscalationQueueItem | null;
  onClose: () => void;
  onSubmit: (request: EscalationResolutionRequest) => Promise<void> | void;
  supervisorId?: number;
  loading?: boolean;
}

export const EscalationQuickActionModal: React.FC<EscalationQuickActionModalProps> = ({
  opened,
  item,
  onClose,
  onSubmit,
  supervisorId,
  loading = false,
}) => {
  const { t } = useTranslation();

  const [decision, setDecision] = useState<EscalationDecision>('UNLOCK_AND_PROCEED');
  const [justification, setJustification] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const resetState = () => {
    setDecision('UNLOCK_AND_PROCEED');
    setJustification('');
    setError(null);
    setSubmitting(false);
  };

  const handleClose = () => {
    resetState();
    onClose();
  };

  if (!item) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);

    if (!justification.trim() || justification.trim().length < 5) {
      setError(
        t(
          'landing.escalationModal.justificationRequired',
          'A written justification (min 5 characters) is mandatory for audit and compliance.',
        ),
      );
      return;
    }

    try {
      setSubmitting(true);
      await onSubmit({
        jobId: item.jobId,
        decision,
        justificationText: justification.trim(),
        supervisorId,
      });
      resetState();
      onClose();
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : 'Failed to apply resolution. Please try again.';
      setError(message);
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
          <ShieldExclamationIcon className="w-5 h-5 text-danger-600 dark:text-danger-400" />
          <Text fw={700} size="lg">
            {t('landing.escalationModal.title', 'Supervisor Escalation Review')}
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

          {/* Job Overview Box */}
          <Paper withBorder p="sm" radius="md" className="bg-slate-50 dark:bg-slate-800/60">
            <Group justify="space-between" align="center" mb="xs">
              <Text size="sm" fw={700} className="font-mono">
                {item.jobId}
              </Text>
              <Badge color="danger" variant="light" size="sm">
                {item.severity ? `${item.severity} SEVERITY` : 'Severity unavailable'}
              </Badge>
            </Group>
            <Group gap="md">
              <Text size="xs" c="dimmed">
                Device: <span className="font-semibold text-slate-800 dark:text-slate-200">{item.deviceId}</span>
              </Text>
              <Text size="xs" c="dimmed">
                Category: <span className="font-semibold text-slate-800 dark:text-slate-200">{item.unuCategoryName}</span>
              </Text>
              <Text size="xs" c="dimmed">
                Operator: <span className="font-semibold text-slate-800 dark:text-slate-200">{item.assignedOperator}</span>
              </Text>
            </Group>
          </Paper>

          {/* Defect / Hard-Stop Trigger Detail */}
          <Paper withBorder p="sm" radius="md" className="border-danger-200 dark:border-danger-900/60 bg-danger-50/40 dark:bg-danger-950/20">
            <Text size="xs" fw={700} c="danger.7" tt="uppercase" mb={4}>
              {t('landing.escalationModal.failureReason', 'Triggered Hard-Stop / Defect Reason')}
            </Text>
            <Text size="sm" fw={600} className="text-slate-900 dark:text-white">
              {item.escalationReason || 'Reason unavailable'}
            </Text>
            {item.failedRuleId && (
              <Text size="xs" c="dimmed" mt={4} className="font-mono">
                Triggered Rule ID: {item.failedRuleId}
              </Text>
            )}
          </Paper>

          {/* Resolution Decisions */}
          <Radio.Group
            value={decision}
            onChange={(val) => setDecision(val as EscalationDecision)}
            label={t('landing.escalationModal.decisionLabel', 'Resolution Decision')}
            required
          >
            <Stack gap="xs" mt="xs">
              <Radio
                value="UNLOCK_AND_PROCEED"
                label={t(
                  'landing.escalationModal.unlockResume',
                  'Unlock & Resume Workflow (Override Hard-Stop)',
                )}
                color="brand"
              />
              <Radio
                value="ROUTE_TECHNICIAN"
                label={t(
                  'landing.escalationModal.routeTech',
                  'Route to Technical Repair Workbench',
                )}
                color="secondary"
              />
              <Radio
                value="SCRAP_DEVICE"
                label={t('landing.escalationModal.scrap', 'Scrap & Route to Material Recycling')}
                color="danger"
              />
            </Stack>
          </Radio.Group>

          {/* Mandatory Justification */}
          <Textarea
            label={t(
              'landing.escalationModal.justificationLabel',
              'Mandatory Justification / Safety Override Rationale',
            )}
            placeholder={t(
              'landing.escalationModal.justificationPlaceholder',
              'Document technical reasoning, replacement part verification, or safety risk sign-off...',
            )}
            description={t(
              'landing.escalationModal.justificationRequired',
              'A written justification is mandatory for audit and compliance.',
            )}
            value={justification}
            onChange={(e) => setJustification(e.currentTarget.value)}
            required
            rows={3}
            radius="md"
          />

          <Group justify="flex-end" gap="sm" mt="md">
            <Button variant="default" radius="md" onClick={handleClose} disabled={submitting || loading}>
              {t('cancel', 'Cancel')}
            </Button>
            <Button
              type="submit"
              color={decision === 'SCRAP_DEVICE' ? 'danger' : 'brand'}
              radius="md"
              loading={submitting || loading}
            >
              {t('landing.escalationModal.submit', 'Confirm & Apply Resolution')}
            </Button>
          </Group>
        </Stack>
      </form>
    </Modal>
  );
};

export default EscalationQuickActionModal;
