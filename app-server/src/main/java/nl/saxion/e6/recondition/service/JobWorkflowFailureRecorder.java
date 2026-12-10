package nl.saxion.e6.recondition.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Logger;
import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.entity.JobAudit;
import nl.saxion.e6.recondition.domain.entity.Job;
import nl.saxion.e6.recondition.domain.workflow.WorkflowInvalidation;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;
import nl.saxion.e6.recondition.domain.workflow.WorkflowRehydration;
import nl.saxion.e6.recondition.domain.workflow.WorkflowSnapshot;
import nl.saxion.e6.recondition.repository.JobAuditDao;
import nl.saxion.e6.recondition.repository.JobDao;
import nl.saxion.e6.recondition.repository.ConfigurationPayloadDao;

@ApplicationScoped
public class JobWorkflowFailureRecorder {
  private static final Logger LOG = Logger.getLogger(JobWorkflowFailureRecorder.class.getName());
  @Inject JobDao jobs;
  @Inject JobRevisionBoundary revisions;
  @Inject JobAuditDao audits;
  @Inject
  JobWorkflowPersistence runtime;
  @Inject ConfigurationPayloadDao payloads;
  @Inject ObjectMapper json;

  @Transactional(value = Transactional.TxType.REQUIRES_NEW, rollbackOn = Exception.class)
  public void record(Long jobId, long organizationId, long observedRevision, String issuer,
      String subject, Throwable failure) throws Exception {
    var job = revisions.lock(jobId, organizationId).orElseThrow(() -> new IllegalStateException("Job missing during failure recording"));
    var lifecycle = WorkflowLifecycle.valueOf(job.getStatus().name());
    boolean changed = job.getVersion() != observedRevision;
    boolean transition = !changed && !lifecycle.isTerminal();
    var trace = new StringWriter();
    failure.printStackTrace(new PrintWriter(trace));
    JobWorkflowPersistence.State state = null;
    if (transition) {
      try {
        state = synchronizedState(job, lifecycle);
      } catch (IllegalArgumentException | IllegalStateException e) {
        LOG.log(java.util.logging.Level.SEVERE, "ALERT: unsafe workflow state for job " + jobId, e);
      }
    }
    if (transition) {
      if (state != null) {
        runtime.write(jobId, organizationId, observedRevision, state.snapshot(), WorkflowLifecycle.FAILED,
            state.cursor(), "FAILURE", List.of(), new WorkflowInvalidation(List.of()));
      } else {
        job.markWorkflowWrite();
      }
      job.setStatus(JobStatus.FAILED);
      job.setEscalationContext(null);
    } else {
      job.markWorkflowWrite();
    }
    var detail = json.writeValueAsString(new FailureDetail(trace.toString(), lifecycle.name(),
        transition ? WorkflowLifecycle.FAILED.name() : lifecycle.name(), observedRevision, changed));
    var event = new JobAudit(jobId, UUID.randomUUID().toString(), organizationId,
        "WORKFLOW_FAILURE", detail, issuer, subject);
    if (!audits.insertIfAbsent(event)) throw new IllegalStateException("Duplicate failure audit event");
    jobs.flush();
    if (changed) LOG.severe("ALERT: workflow changed before failure recording for job " + jobId);
  }

  private JobWorkflowPersistence.State synchronizedState(Job job, WorkflowLifecycle lifecycle) {
    var state = runtime.readState(job.getId(), job.getOrganizationId())
        .orElseThrow(() -> new IllegalStateException("Workflow state missing"));
    var payload = payloads.find(job.getConfigurationPayloadId()).orElse(null);
    if (state.lifecycle() != lifecycle || payload == null
        || !WorkflowSnapshotResolver.SNAPSHOT_SCHEMA.equals(payload.getSchemaVersion())
        || !Objects.equals(state.snapshot(), payload.getPayload()))
      throw new IllegalStateException("Inconsistent workflow state or snapshot");
    JobWorkflowPersistence.validateSnapshot(state.snapshot());
    try {
      if (!Objects.equals(job.getCursor(), json.writeValueAsString(state.cursor())))
        throw new IllegalStateException("Inconsistent job cursor");
      var events = runtime.readEvents(job.getId(), job.getOrganizationId());
      try {
        var adapter = new WorkflowRehydration(json.readValue(state.snapshot(), WorkflowSnapshot.class));
        JobWorkflowPersistence.replay(adapter, events, state);
      } catch (RuntimeException e) {
        throw new IllegalStateException("Inconsistent workflow replay", e);
      }
      return state;
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalStateException("Invalid workflow snapshot or cursor", e);
    }
  }

  private record FailureDetail(String error, String previous, String next, long observedRevision, boolean changed) {}
}