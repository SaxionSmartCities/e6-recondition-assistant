package nl.saxion.e6.recondition.domain.projection;

import java.time.OffsetDateTime;
import nl.saxion.e6.recondition.domain.entity.Device;
import nl.saxion.e6.recondition.domain.entity.Job;

/** Dashboard queue row: a workflow job with its device and directly queryable details. */
public record WorkflowDashboardRow(
    Job job,
    Device device,
    Long deviceFamilyId,
    String operatorDisplayName,
    OffsetDateTime lastEventAt) {}
