package nl.saxion.e6.recondition.domain.projection;

import nl.saxion.e6.recondition.domain.JobStatus;
import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;

public record WorkflowRuntimeStateSummary(String snapshot, JobStatus lifecycle, WorkflowCursor cursor, long revision) {}