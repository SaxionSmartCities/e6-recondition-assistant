package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.api.v1.model.PublicationAssignment;
import nl.saxion.e6.recondition.api.v1.model.PublicationConflict;
import nl.saxion.e6.recondition.api.v1.model.PublicationContext;
import nl.saxion.e6.recondition.api.v1.model.PublicationImpactReport;
import nl.saxion.e6.recondition.api.v1.model.PublicationLayerChange;
import nl.saxion.e6.recondition.service.PublicationImpactService;

public final class PublicationImpactMapper {
    private PublicationImpactMapper() {}

    public static PublicationImpactReport map(PublicationImpactService.Report report) {
        return new PublicationImpactReport().candidateId(report.candidateId())
                .candidateRevision(report.candidateRevision()).fingerprint(report.fingerprint())
                .changes(report.changes().stream().map(PublicationImpactMapper::map).toList())
                .newlyUnavailable(report.newlyUnavailable().stream().map(c -> new PublicationContext()
                        .typeId(c.typeId()).organizationId(c.organizationId())).toList())
                .conflicts(report.conflicts().stream().map(PublicationImpactMapper::map).toList());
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