package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.api.v1.model.PublicationAssignment;
import nl.saxion.e6.recondition.api.v1.model.PublicationConflict;
import nl.saxion.e6.recondition.api.v1.model.PublicationContext;
import java.util.List;
import nl.saxion.e6.recondition.api.v1.model.PublicationLayerChange;
import nl.saxion.e6.recondition.service.PublicationImpactService;

public final class PublicationImpactMapper {
    private PublicationImpactMapper() {}

    public record Response(Long candidateId, int candidateRevision, String fingerprint,
            List<PublicationLayerChange> changes, List<PublicationContext> newlyUnavailable,
            List<PublicationConflict> conflicts, List<PublicationImpactService.Availability> availability) {}

    public static Response map(PublicationImpactService.Report report) {
        return new Response(report.candidateId(), report.candidateRevision(), report.fingerprint(),
                report.changes().stream().map(PublicationImpactMapper::map).toList(),
                report.newlyUnavailable().stream().map(c -> new PublicationContext()
                        .typeId(c.typeId()).organizationId(c.organizationId())).toList(),
                report.conflicts().stream().map(PublicationImpactMapper::map).toList(), report.availability());
    }

    public static PublicationConflict map(PublicationImpactService.Conflict conflict) {
        return new PublicationConflict().typeId(conflict.typeId())
                .layer(PublicationConflict.LayerEnum.valueOf(conflict.layer().name()))
                .organizationId(conflict.organizationId()).setIds(conflict.setIds());
    }

    private static PublicationLayerChange map(PublicationImpactService.LayerChange change) {
        return new PublicationLayerChange().typeId(change.typeId())
                .layer(PublicationLayerChange.LayerEnum.valueOf(change.layer().name()))
                .organizationId(change.organizationId()).before(map(change.before()))
                .after(map(change.after())).lost(change.lost());
    }

    private static PublicationAssignment map(PublicationImpactService.Assignment assignment) {
        return new PublicationAssignment().setId(assignment.setId()).versionId(assignment.versionId())
                .conflictingSetIds(assignment.conflictingSetIds());
    }
}