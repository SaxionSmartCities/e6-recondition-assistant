package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.ForbiddenException;
import java.util.Collection;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowExecution;
import nl.saxion.e6.recondition.domain.workflow.WorkflowOutcome;

/** Nontransactional boundary: the answer transaction must finish before recording its failure. */
@ApplicationScoped
public class JobWorkflowAnswerOrchestrator {
  private static final Logger LOG = Logger.getLogger(JobWorkflowAnswerOrchestrator.class.getName());
  @Inject
  JobWorkflowApplicationService service;
  @Inject
  JobWorkflowFailureRecorder recorder;

  public static final class Attempt {
    private Attempt() {}
    private Long organizationId;
    private String issuer;
    private String subject;

    void authorized(long organizationId, String issuer, String subject) {
      this.organizationId = organizationId;
      this.issuer = issuer;
      this.subject = subject;
    }
  }

  public static final class Rejected extends IllegalStateException {
    public Rejected(String message) { super(message); }
  }

  @Transactional(Transactional.TxType.NOT_SUPPORTED)
  public JobWorkflowApplicationService.Result answer(Long jobId, long revision, WorkflowCursor cursor,
                                                     WorkflowOutcome.Answer answer) {
    if (jobId == null || revision < 0 || cursor == null || answer == null)
      throw new Rejected("Job, non-negative revision, cursor and answer required");
    var attempt = new Attempt();
    return execute(jobId, revision, attempt, () -> service.answer(jobId, revision, cursor, answer, attempt));
  }

  @Transactional(Transactional.TxType.NOT_SUPPORTED)
  public JobWorkflowApplicationService.Result answer(Long jobId, long revision, WorkflowCursor cursor,
      WorkflowOutcome.Answer answer, Collection<UUID> defect, Collection<UUID> finals) {
    if (jobId == null || cursor == null || answer == null || revision < 0) {
      throw new Rejected("Job, non-negative revision, cursor and answer required");
    }
    var attempt = new Attempt();
    return execute(jobId, revision, attempt, () -> service.answer(jobId, revision, cursor, answer, attempt, defect, finals));
  }

  @Transactional(Transactional.TxType.NOT_SUPPORTED)
  public JobWorkflowApplicationService.Result command(Long jobId, long revision, WorkflowCursor cursor,
      WorkflowExecution.Command command) {
    if (jobId == null || cursor == null || command == null || revision < 0)
      throw new Rejected("Job, non-negative revision, cursor and command required");
    var attempt = new Attempt();
    return execute(jobId, revision, attempt, () -> service.command(jobId, revision, cursor, command, attempt));
  }

  @Transactional(Transactional.TxType.NOT_SUPPORTED)
  public JobWorkflowApplicationService.Result terminate(Long jobId, long revision, WorkflowCursor cursor,
      String justification) {
    if (jobId == null || cursor == null || revision < 0 || justification == null || justification.isBlank())
      throw new Rejected("Job, non-negative revision, cursor and justification required");
    var attempt = new Attempt();
    return execute(jobId, revision, attempt, () -> service.terminate(jobId, revision, cursor, justification, attempt));
  }

  @Transactional(Transactional.TxType.NOT_SUPPORTED)
  public JobWorkflowApplicationService.Result review(Long jobId, long revision, WorkflowExecution.Decision decision,
      String justification) {
    if (jobId == null || revision < 0 || decision == null || justification == null || justification.isBlank())
      throw new Rejected("Job, non-negative revision, decision and justification required");
    var attempt = new Attempt();
    return execute(jobId, revision, attempt, () -> service.review(jobId, revision, decision, justification, attempt));
  }

  @Transactional(Transactional.TxType.NOT_SUPPORTED)
  public JobWorkflowApplicationService.Result review(Long jobId, long revision, WorkflowExecution.Decision decision,
      String justification, Collection<UUID> finals) {
    if (jobId == null || revision < 0 || decision == null || justification == null || justification.isBlank())
      throw new Rejected("Job, non-negative revision, decision and justification required");
    var attempt = new Attempt();
    return execute(jobId, revision, attempt, () -> service.review(jobId, revision, decision, justification, attempt, finals));
  }

  @Transactional(Transactional.TxType.NOT_SUPPORTED)
  public JobWorkflowApplicationService.Result repairDecision(Long jobId, long revision,
      WorkflowExecution.RepairDecision decision, String justification, Collection<UUID> finals) {
    if (jobId == null || revision < 0 || decision == null || justification == null || justification.isBlank())
      throw new Rejected("Job, non-negative revision, decision and justification required");
    var attempt = new Attempt();
    return execute(jobId, revision, attempt, () -> service.repairDecision(jobId, revision, decision, justification, attempt, finals));
  }

  private JobWorkflowApplicationService.Result execute(Long jobId, long revision, Attempt attempt,
      java.util.function.Supplier<JobWorkflowApplicationService.Result> operation) {
    try {
      return operation.get();
    } catch (Exception failure) {
      if (attempt.organizationId != null && !expected(failure)) {
        try {
          recorder.record(jobId, attempt.organizationId, revision, attempt.issuer, attempt.subject, failure);
        } catch (Exception recordingFailure) {
          LOG.log(Level.SEVERE, "ALERT: workflow failure could not be recorded for job " + jobId, recordingFailure);
          failure.addSuppressed(recordingFailure);
        }
      }
      if (failure instanceof RuntimeException runtimeFailure) throw runtimeFailure;
      throw new IllegalStateException("Workflow answer transaction failed", failure);
    }
  }

  private boolean expected(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof Rejected || cause instanceof jakarta.ws.rs.ClientErrorException
          || cause instanceof SecurityException
          || cause instanceof OptimisticLockException || cause instanceof PessimisticLockException
          || cause instanceof LockTimeoutException) return true;
      if (cause.getCause() == cause) break;
    }
    return false;
  }
}