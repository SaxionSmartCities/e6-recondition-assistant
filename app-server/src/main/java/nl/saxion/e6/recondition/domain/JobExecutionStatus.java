package nl.saxion.e6.recondition.domain;

import java.util.EnumSet;
import java.util.List;

/**
 * Domain representation of a workflow's execution lifecycle status, independent of the underlying
 * execution engine.
 */
public enum JobExecutionStatus {
  /**
   * Sentinel value: The default value used when no status is set or filtered. It does not represent
   * an actual runtime state of a workflow.
   */
  UNSPECIFIED,

  /**
   * Open status: The workflow execution is active in the system and actively progressing through
   * its code or waiting on an event such as a timer, Signal, Update, or Activity completion.
   */
  RUNNING,

  /**
   * Closed status: The workflow function returned normally without throwing an unhandled error or
   * exception.
   */
  COMPLETED,

  /**
   * Closed status: The workflow execution terminated due to an unhandled application error or
   * non-retryable failure in the workflow code.
   */
  FAILED,

  /**
   * Closed status: The workflow execution received a cancellation request, caught it, performed any
   * programmed cleanup logic, and exited gracefully.
   */
  CANCELED,

  /**
   * Closed status: The workflow execution was forcefully stopped immediately—either by an external
   * user/system API call or by exceeding hard system limits like the maximum Event History size. No
   * cleanup code inside the workflow is allowed to run.
   */
  TERMINATED,

  /**
   * Closed status: The workflow execution closed itself voluntarily and atomically spawned a new
   * Workflow Execution (a new Run) with the same Workflow ID and a fresh Event History. This
   * prevents history bloat in long-running workflows.
   */
  CONTINUED_AS_NEW,

  /**
   * Closed status: The workflow execution exceeded its configured WorkflowExecutionTimeout or
   * WorkflowRunTimeout.
   */
  TIMED_OUT,

  /**
   * Open status: The workflow execution has been manually paused. It remains Open, but the service
   * stops dispatching new Workflow Tasks to Workers until the execution is unpaused.
   */
  PAUSED,

  /**
   * Fallback value when the execution status is unknown or cannot be parsed.
   */
  UNKNOWN;

  /**
   * Converts a string representation to a {@link JobExecutionStatus}.
   *
   * @param status the string status name
   * @return the corresponding {@link JobExecutionStatus}, or {@link #UNKNOWN} if invalid/null
   */
  public static JobExecutionStatus fromString(String status) {
    if (status == null || status.isBlank()) {
      return UNKNOWN;
    }
    try {
      return JobExecutionStatus.valueOf(status.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      return UNKNOWN;
    }
  }

  public static List<JobExecutionStatus> getOpenStates() {
    return List.of(RUNNING, PAUSED);
  }

  public static List<JobExecutionStatus> getClosedStates() {
    var closed = EnumSet.complementOf(EnumSet.copyOf(getOpenStates()));
    closed.removeAll(EnumSet.of(UNSPECIFIED, UNKNOWN));
    return List.copyOf(closed);
  }
}