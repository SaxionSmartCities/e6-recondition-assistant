import { Link, useParams } from 'react-router-dom';
import { Alert, Anchor, Box, Container, Fieldset, MantineProvider, Stack, Title } from '@mantine/core';
import { theme } from '../../theme/theme';
import { useAuth } from '../../context/useAuth';
import { parseJobId, readPendingStart, START_PENDING } from './workflowStorage';
import { useWorkflowJob } from './hooks/useWorkflowJob';
import { WorkflowStartSection } from './components/WorkflowStartSection';
import { WorkflowHeader } from './components/WorkflowHeader';
import { PendingUploadRecoveryBanner } from './components/PendingUploadRecoveryBanner';
import { SafetyHandlingBanner } from './components/SafetyHandlingBanner';
import { RuleExecutionCard } from './components/RuleExecutionCard';
import { EscalationReviewCard } from './components/EscalationReviewCard';
import { RepairResolutionCard } from './components/RepairResolutionCard';
import { LifecycleActionBar } from './components/LifecycleActionBar';
import { EvidenceAccordion } from './components/EvidenceAccordion';

export { parseJobId, readPendingStart, START_PENDING };

export default function WorkflowPage() {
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
    <MantineProvider theme={theme}>
      <Container size="xl" p="lg" fluid>
        <Stack gap="md">
          <Box>
            <Anchor component={Link} to="/" size="sm" fw={500}>
              Back to jobs
            </Anchor>
          </Box>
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
                  <EvidenceAccordion
                    state={job.state}
                    disabled={job.busy || job.blocked || !!job.pendingJob || job.pendingCorrection}
                    disabledLinks={
                      job.busy || job.blocked || !!job.pendingJob || job.pendingResolution
                    }
                    onState={job.setState}
                    onPendingResolution={job.setPendingResolution}
                    onPendingCorrection={job.setPendingCorrection}
                    onReload={() => void job.reload()}
                  />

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

                    {job.state.lifecycle === 'ESCALATED' && canReview && (
                      <EscalationReviewCard
                        decision={job.decision}
                        onDecisionChange={job.setDecision}
                        justification={job.justification}
                        onJustificationChange={job.setJustification}
                        finalPhotos={job.finalPhotos}
                        onFinalPhotosChange={job.setFinalPhotos}
                        busy={job.busy}
                        blocked={job.blocked}
                        onReview={() => void job.submitReview()}
                      />
                    )}

                    {job.state.lifecycle === 'IN_REPAIR' && canReview && (
                      <RepairResolutionCard
                        repairDecision={job.repairDecision}
                        onRepairDecisionChange={job.setRepairDecision}
                        justification={job.justification}
                        onJustificationChange={job.setJustification}
                        finalPhotos={job.finalPhotos}
                        onFinalPhotosChange={job.setFinalPhotos}
                        busy={job.busy}
                        blocked={job.blocked}
                        onRepair={() => void job.submitRepair()}
                      />
                    )}

                    <LifecycleActionBar
                      state={job.state}
                      canGoBack={job.canGoBack}
                      canHandover={canHandover}
                      canReview={canReview}
                      busy={job.busy}
                      blocked={job.blocked}
                      terminationJustification={job.terminationJustification}
                      onTerminationJustificationChange={job.setTerminationJustification}
                      onCommand={job.executeCommand}
                    />
                  </Fieldset>
                </>
              )}
            </Stack>
          )}
        </Stack>
      </Container>
    </MantineProvider>
  );
}
