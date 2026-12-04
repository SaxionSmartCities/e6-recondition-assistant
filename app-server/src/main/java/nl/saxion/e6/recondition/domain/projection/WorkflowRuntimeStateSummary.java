package nl.saxion.e6.recondition.domain.projection;

import nl.saxion.e6.recondition.domain.workflow.WorkflowCursor;
import nl.saxion.e6.recondition.domain.workflow.WorkflowLifecycle;

public record WorkflowRuntimeStateSummary(String snapshot, WorkflowLifecycle lifecycle, WorkflowCursor cursor, long revision) {}