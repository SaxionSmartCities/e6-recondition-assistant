import { Link, useParams } from 'react-router-dom';
import {
  Alert,
  Anchor,
  Breadcrumbs,
  Button,
  Container,
  Fieldset,
  Group,
  Stack,
  Text,
  Title,
} from '@mantine/core';
import { ArrowLeftIcon } from '@heroicons/react/24/outline';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../../context/useAuth';
import { parseJobId, readPendingStart, START_PENDING } from './workflowStorage';
import { useWorkflowJob } from './hooks/useWorkflowJob';
import { WorkflowStartSection } from './components/WorkflowStartSection';
import { WorkflowHeader } from './components/WorkflowHeader';
import { PendingUploadRecoveryBanner } from './components/PendingUploadRecoveryBanner';
import { SafetyHandlingBanner } from './components/SafetyHandlingBanner';
import { RuleExecutionCard } from './components/RuleExecutionCard';
import { WorkflowCompletionCard } from './components/WorkflowCompletionCard';
import { EscalationReviewCard } from './components/EscalationReviewCard';
import { RepairResolutionCard } from './components/RepairResolutionCard';
import { LifecycleActionBar } from './components/LifecycleActionBar';
import { EvidenceAccordion } from './components/EvidenceAccordion';

export { parseJobId, readPendingStart, START_PENDING };

export default function WorkflowPage() {
  const { t } = useTranslation();
  const { user } = useAuth();
  const { jobId: routeJobId } = useParams();
  const jobId = parseJobId(routeJobId);
  const job = useWorkflowJob(jobId);

  const canHandover =
    user?.roles.some((role) =>
      ['operator', 'technician', 'supervisor', 'administrator'].includes(role),
    ) ?? false;
  const canReview =
    user?.roles.some((role) => ['technician', 'supervisor', 'administrator'].includes(role)) ??
    false;

  return (
    <Container size="xl" p="lg" fluid>
      <Stack gap="md">
        <Group justify="space-between" align="center" wrap="wrap" gap="xs">
          <Breadcrumbs separator="→">
            <Anchor component={Link} to="/" size="sm" fw={500}>
              {t('navigation.jobsDashboard', 'Jobs Dashboard')}
            </Anchor>
            <Text size="sm" c="dimmed">
              {!jobId ? t('navigation.deviceIntake', 'Device Intake') : `Job ${jobId}`}
            </Text>
          </Breadcrumbs>
          <Button
            component={Link}
            to="/"
            variant="subtle"
            size="xs"
            leftSection={<ArrowLeftIcon style={{ width: 14, height: 14 }} />}
          >
            {t('navigation.backToJobs', 'Back to jobs')}
          </Button>
        </Group>
        <Title order={1} size="h2">Workflow</Title>
        {job.error && <Alert color="danger" variant="light">{job.error}</Alert>}

        {routeJobId !== undefined && jobId === undefined ? (
          <Alert color="danger" variant="light">Invalid job ID.</Alert>
        ) : !jobId ? (
          <WorkflowStartSection />
        ) : (
          <Stack component="section" gap="md">
            <WorkflowHeader
              jobId={jobId}
              state={job.state}
              busy={job.busy}
              onReload={() => void job.reload()}
            />

            <PendingUploadRecoveryBanner
              pendingJob={job.pendingJob}
              investigatedPending={job.investigatedPending}
              busy={job.busy}
              onRetry={() => void job.retryPendingJob()}
              onRecover={(mode) => void job.recoverPendingJob(mode)}
            />

            {job.state && job.state.jobId === jobId && (
              <>
                <Fieldset
                  variant="unstyled"
                  disabled={!!job.pendingJob || job.pendingResolution || job.pendingCorrection}
                >
                  <SafetyHandlingBanner
                    jobId={jobId}
                    state={job.state}
                    urgent={job.urgent}
                    technicians={job.technicians}
                  />

                  <RuleExecutionCard
                    state={job.state}
                    payload={job.payload}
                    payloadId={job.payloadId}
                    payloadResult={job.payloadResult}
                    identity={job.identity}
                    currentRule={job.currentRule}
                    supported={job.supported}
                    busy={job.busy}
                    blocked={job.blocked}
                    answer={job.answer}
                    onAnswerChange={job.setAnswer}
                    defectPhotos={job.defectPhotos}
                    onDefectPhotosChange={job.setDefectPhotos}
                    finalPhotos={job.finalPhotos}
                    onFinalPhotosChange={job.setFinalPhotos}
                    previewKey={job.previewKey}
                    activePreview={job.activePreview}
                    onRetryPayload={job.retryPayload}
                    onRetryPreview={job.retryPreview}
                    onSubmit={(overrideAnswer?: string) => void job.submitAnswer(overrideAnswer)}
                  />

                  {['COMPLETED', 'SCRAPPED', 'TERMINATED', 'FAILED'].includes(
                    job.state.lifecycle,
                  ) && <WorkflowCompletionCard state={job.state} />}

                  {job.state.lifecycle === 'ESCALATED' && canReview && (
                    <EscalationReviewCard
                      busy={job.busy}
                      blocked={job.blocked}
                      onReview={(decision, justification, finalPhotos) =>
                        void job.submitReview(decision, justification, finalPhotos)
                      }
                    />
                  )}

                  {job.state.lifecycle === 'IN_REPAIR' && canReview && (
                    <RepairResolutionCard
                      busy={job.busy}
                      blocked={job.blocked}
                      onRepair={(repairDecision, justification, finalPhotos) =>
                        void job.submitRepair(repairDecision, justification, finalPhotos)
                      }
                    />
                  )}

                  <LifecycleActionBar
                    state={job.state}
                    canGoBack={job.canGoBack}
                    canHandover={canHandover}
                    canReview={canReview}
                    busy={job.busy}
                    blocked={job.blocked}
                    onCommand={job.executeCommand}
                  />
                </Fieldset>

                <EvidenceAccordion
                  state={job.state}
                  disabled={job.busy || job.blocked || !!job.pendingJob || job.pendingCorrection}
                  disabledLinks={
                    job.busy || job.blocked || !!job.pendingJob || job.pendingResolution
                  }
                  pendingResolution={job.pendingResolution}
                  pendingCorrection={job.pendingCorrection}
                  onState={job.setState}
                  onPendingResolution={job.setPendingResolution}
                  onPendingCorrection={job.setPendingCorrection}
                  onReload={() => void job.reload()}
                  payload={job.payload}
                />
              </>
            )}
          </Stack>
        )}
      </Stack>
    </Container>
  );
}
